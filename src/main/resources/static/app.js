/* ============================================================
 * 填表公式表达式引擎（前端沙箱：不使用 eval，只支持基础运算与 SUM）
 * 语法：数字、字段引用(qty / items.amount)、+ - * / %、括号、SUM(明细.字段)
 * ============================================================ */
function toNumber(value) {
  if (value === null || value === undefined || value === '') return 0;
  const n = Number(value);
  return Number.isFinite(n) ? n : 0;
}

function resolveRef(name, ctx) {
  if (ctx.row && Object.prototype.hasOwnProperty.call(ctx.row, name)) {
    return toNumber(ctx.row[name]);
  }
  if (name.indexOf('.') >= 0) {
    const parts = name.split('.');
    const rows = (ctx.details && ctx.details[parts[0]]) || [];
    return rows.reduce((sum, row) => sum + toNumber(row[parts[1]]), 0);
  }
  if (ctx.master && Object.prototype.hasOwnProperty.call(ctx.master, name)) {
    return toNumber(ctx.master[name]);
  }
  return 0;
}

function evalExpression(expr, ctx) {
  if (!expr || !String(expr).trim()) return 0;
  const tokens = String(expr).match(/\d+(?:\.\d+)?|[A-Za-z_]\w*(?:\.[A-Za-z_]\w*)*|[()+\-*\/%]/g) || [];

  let pos = 0;
  const peek = () => tokens[pos];
  const next = () => tokens[pos++];

  function parseExpr() {
    let value = parseTerm();
    while (peek() === '+' || peek() === '-') {
      const op = next();
      const right = parseTerm();
      value = op === '+' ? value + right : value - right;
    }
    return value;
  }

  function parseTerm() {
    let value = parseFactor();
    while (peek() === '*' || peek() === '/' || peek() === '%') {
      const op = next();
      const right = parseFactor();
      if (op === '*') value *= right;
      else if (op === '/') value = right === 0 ? 0 : value / right;
      else value = right === 0 ? 0 : value % right;
    }
    return value;
  }

  function parseFactor() {
    const token = peek();
    if (token === undefined) return 0;
    if (token === '(') {
      next();
      const value = parseExpr();
      if (peek() === ')') next();
      return value;
    }
    if (token === '-') {
      next();
      return -parseFactor();
    }
    if (/^\d/.test(token)) {
      next();
      return parseFloat(token);
    }
    const name = next();
    if (name === 'SUM' && peek() === '(') {
      next();
      const ref = next();
      if (peek() === ')') next();
      return resolveRef(ref, { master: {}, details: ctx.details, row: null });
    }
    if (peek() === '(') {
      let depth = 1;
      next();
      while (peek() !== undefined && depth > 0) {
        const t = next();
        if (t === '(') depth++;
        else if (t === ')') depth--;
      }
      return 0;
    }
    return resolveRef(name, ctx);
  }

  const result = parseExpr();
  return Number.isFinite(result) ? result : 0;
}

function round2(value) {
  return Math.round((value + Number.EPSILON) * 100) / 100;
}

/**
 * 执行填表公式（ruleType=1）。以变更事件为起点，按依赖链递归触发。
 */
function applyClientRules(meta, state, change) {
  if (!meta || !meta.rules) return;
  const rules = meta.rules.filter(r =>
    Number(r.ruleType) === 1 && Number(r.isEnable) !== 0 && r.triggerEvent === 'onChange');

  const queue = [change];
  let guard = 0;

  while (queue.length && guard < 100) {
    guard++;
    const current = queue.shift();
    for (const rule of rules) {
      let condition = {};
      try {
        condition = JSON.parse(rule.triggerCondition || '{}');
      } catch (e) {
        continue;
      }
      if (condition.scope !== current.scope) continue;
      if (condition.scope === 'detail' && condition.detailCode !== current.detailCode) continue;
      if (condition.field !== current.field) continue;

      let actions = [];
      try {
        actions = JSON.parse(rule.actionList || '[]');
      } catch (e) {
        continue;
      }

      for (const action of actions) {
        if (action.type !== 'assign' || !action.target) continue;
        const ctx = { master: state.masterData, details: state.details, row: current.row || null };
        const value = round2(evalExpression(action.expr, ctx));

        if (action.target.scope === 'master') {
          if (toNumber(state.masterData[action.target.field]) !== value) {
            state.masterData[action.target.field] = value;
            queue.push({ scope: 'master', field: action.target.field, row: null });
          }
        } else if (action.target.scope === 'detail' && current.row) {
          if (toNumber(current.row[action.target.field]) !== value) {
            current.row[action.target.field] = value;
            queue.push({
              scope: 'detail',
              detailCode: action.target.detailCode,
              field: action.target.field,
              row: current.row
            });
          }
        }
      }
    }
  }
}

/* ============================================================
 * 后端请求封装
 * ============================================================ */
async function api(url, options) {
  const response = await fetch(url, options);
  const text = await response.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch (e) {
      data = null;
    }
  }
  if (!response.ok) {
    const message = data && data.message ? data.message : '请求失败（HTTP ' + response.status + '）';
    throw new Error(message);
  }
  return data;
}

/* ============================================================
 * Vue 应用
 * ============================================================ */
const { createApp } = Vue;

createApp({
  data() {
    return {
      templates: [],
      activeCode: null,
      meta: null,
      forms: [],
      view: 'list',
      current: { formId: null, formNo: '', flowStatus: 'DRAFT', masterData: {}, details: {} },
      saving: false,
      toast: ''
    };
  },

  computed: {
    listFields() {
      if (!this.meta) return [];
      return this.meta.masterFields.filter(f => Number(f.isPk) !== 1).slice(0, 4);
    }
  },

  async mounted() {
    await this.loadTemplates();
  },

  methods: {
    async loadTemplates() {
      try {
        this.templates = await api('/api/templates');
        if (this.templates.length) {
          await this.selectTemplate(this.templates[0]);
        }
      } catch (e) {
        this.showError(e);
      }
    },

    async selectTemplate(template) {
      this.activeCode = template.templateCode;
      this.view = 'list';
      try {
        this.meta = await api('/api/templates/' + template.templateCode);
        await this.loadForms();
      } catch (e) {
        this.showError(e);
      }
    },

    async loadForms() {
      this.forms = await api('/api/templates/' + this.activeCode + '/forms');
    },

    typeLabel(type) {
      const n = Number(type);
      return n === 1 ? '档案' : n === 2 ? '单据' : '视图';
    },

    statusLabel(status) {
      const map = {
        DRAFT: '草稿', SUBMITTED: '已提交', APPROVING: '审批中',
        PASSED: '已通过', REJECTED: '已驳回', CANCELED: '已作废', LOCKED: '已锁定'
      };
      return map[status] || status;
    },

    inputType(field) {
      if (field.dataType === 'Number') return 'number';
      if (field.dataType === 'Date') return 'date';
      return 'text';
    },

    isReadonly(field) {
      return Number(field.isReadonly) === 1 || Number(field.isVirtual) === 1;
    },

    optionsOf(field) {
      if (!field.validatorMeta) return [];
      try {
        return JSON.parse(field.validatorMeta).options || [];
      } catch (e) {
        return [];
      }
    },

    displayValue(value, field) {
      if (value === null || value === undefined || value === '') return '—';
      if (field.dataType === 'Number') {
        const n = Number(value);
        if (Number.isFinite(n)) {
          return Number.isInteger(n) ? n.toLocaleString('zh-CN') : n.toFixed(2);
        }
      }
      return value;
    },

    formatTime(time) {
      return time ? String(time).replace('T', ' ').slice(0, 19) : '';
    },

    rowsOf(detail) {
      return this.current.details[detail.table.detailCode] || [];
    },

    blankRow(detail) {
      const row = {};
      detail.fields.forEach(field => {
        if (field.dataType === 'Number') {
          const def = Number(field.defaultExpr);
          row[field.fieldCode] = Number.isFinite(def) && field.defaultExpr !== '' ? def : 0;
        } else {
          row[field.fieldCode] = '';
        }
      });
      return row;
    },

    newForm() {
      const masterData = {};
      this.meta.masterFields.forEach(field => {
        if (Number(field.isPk) === 1) {
          masterData[field.fieldCode] = '';
        } else if (field.dataType === 'Number') {
          masterData[field.fieldCode] = toNumber(field.defaultExpr);
        } else if (field.dataType === 'Date') {
          masterData[field.fieldCode] = new Date().toISOString().slice(0, 10);
        } else {
          masterData[field.fieldCode] = field.dataType === 'Select' ? (field.defaultExpr || '') : '';
        }
      });

      const details = {};
      this.meta.detailTables.forEach(detail => {
        details[detail.table.detailCode] = [this.blankRow(detail)];
      });

      this.current = { formId: null, formNo: '', flowStatus: 'DRAFT', masterData, details };
      this.view = 'edit';
    },

    async openForm(formId) {
      try {
        const data = await api('/api/templates/' + this.activeCode + '/forms/' + formId);
        this.current = this.normalize(data);
        this.view = 'edit';
      } catch (e) {
        this.showError(e);
      }
    },

    async deleteForm(item) {
      if (!window.confirm('确定删除单据 ' + item.formNo + ' 吗？删除会触发库存回补等业务公式。')) {
        return;
      }
      try {
        await api('/api/templates/' + this.activeCode + '/forms/' + item.formId, { method: 'DELETE' });
        this.toast = '删除成功';
        setTimeout(() => { this.toast = ''; }, 2200);
        await this.loadForms();
      } catch (e) {
        this.showError(e);
      }
    },

    normalize(data) {
      const masterData = {};
      this.meta.masterFields.forEach(field => {
        const value = data.masterData ? data.masterData[field.fieldCode] : undefined;
        masterData[field.fieldCode] = value !== undefined ? value : (field.dataType === 'Number' ? 0 : '');
      });

      const details = {};
      this.meta.detailTables.forEach(detail => {
        const code = detail.table.detailCode;
        details[code] = data.details && data.details[code] ? data.details[code] : [];
      });

      return {
        formId: data.formId,
        formNo: data.formNo,
        flowStatus: data.flowStatus,
        masterData,
        details
      };
    },

    addRow(detail) {
      this.rowsOf(detail).push(this.blankRow(detail));
      this.refreshTotals(detail);
    },

    removeRow(detail, index) {
      this.rowsOf(detail).splice(index, 1);
      this.refreshTotals(detail);
    },

    refreshTotals(detail) {
      const computedFields = detail.fields.filter(field =>
        Number(field.isReadonly) === 1 || Number(field.isVirtual) === 1);
      computedFields.forEach(field => {
        applyClientRules(this.meta, this.current, {
          scope: 'detail',
          detailCode: detail.table.detailCode,
          field: field.fieldCode,
          row: null
        });
      });
    },

    onMasterChange(field) {
      applyClientRules(this.meta, this.current, { scope: 'master', field: field.fieldCode, row: null });
    },

    onDetailChange(detail, row, field) {
      if (field.dataType === 'Number') {
        row[field.fieldCode] = toNumber(row[field.fieldCode]);
      }
      applyClientRules(this.meta, this.current, {
        scope: 'detail',
        detailCode: detail.table.detailCode,
        field: field.fieldCode,
        row
      });
    },

    async saveForm() {
      this.saving = true;
      try {
        const saved = await api('/api/templates/' + this.activeCode + '/forms', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            formId: this.current.formId,
            masterData: this.current.masterData,
            details: this.current.details
          })
        });
        this.current = this.normalize(saved);
        this.toast = '保存成功';
        setTimeout(() => { this.toast = ''; }, 2200);
        await this.loadForms();
      } catch (e) {
        this.showError(e);
      } finally {
        this.saving = false;
      }
    },

    backToList() {
      this.view = 'list';
      this.loadForms().catch(e => this.showError(e));
    },

    showError(e) {
      this.toast = e && e.message ? e.message : '请求失败';
      setTimeout(() => { this.toast = ''; }, 3500);
    }
  }
}).mount('#app');
