/*
 * 业务公式可视化编辑器前端逻辑单元测试。
 *
 * 不引入 npm 依赖：直接读取 static/app.js，用 vm 沙箱捕获 Vue 应用配置，
 * 再把 methods 绑定到一个可控的上下文对象上，验证 JSON 与可视化模型的双向转换。
 *
 * 运行：node --test src/test/js/rule-editor.test.js
 */
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP_JS = path.resolve(__dirname, '../../main/resources/static/app.js');

const SEED_RULE = {
  ruleId: 4,
  ruleCode: 'out_deduct_stock',
  ruleName: '出库扣减库存',
  ruleType: 2,
  triggerEvent: 'AFTER_SAVE',
  triggerCondition: null,
  actionList: JSON.stringify({
    loop: { over: 'details.items', as: 'row' },
    actions: [
      { type: 'query', templateCode: 'STOCK', as: 'stock',
        match: { goods: '=row.goods', warehouse: '=master.warehouse' } },
      { type: 'assert', expr: 'stock != nil', message: '未找到库存' },
      { type: 'assert', expr: 'stock.qty >= row.qty',
        message: '=(\'库存不足：\' + row.goods)' },
      { type: 'update', target: 'stock', sets: { qty: 'stock.qty - row.qty' } }
    ]
  }),
  isEnable: 1,
  sort: 0
};

function loadAppOptions() {
  const code = fs.readFileSync(APP_JS, 'utf8');
  let options = null;
  const sandbox = {
    Vue: {
      createApp(captured) {
        options = captured;
        return { mount() {} };
      }
    },
    window: { confirm: () => true },
    document: {},
    fetch: () => Promise.reject(new Error('单元测试不发起网络请求')),
    setTimeout: () => 0,
    clearTimeout: () => {},
    console
  };
  vm.createContext(sandbox);
  vm.runInContext(code, sandbox, { filename: APP_JS });
  assert.ok(options, '应能捕获到 Vue 应用配置');
  return options;
}

function createEditorApp() {
  const options = loadAppOptions();
  const app = {
    ...options.data(),
    meta: {
      masterFields: [
        { fieldCode: 'totalAmount', fieldName: '订单金额', dataType: 'Number' }
      ],
      detailTables: [
        { table: { detailCode: 'items', detailName: '出库明细' }, fields: [] }
      ]
    },
    activeCode: 'OUT',
    toast: ''
  };
  Object.entries(options.methods).forEach(([name, fn]) => {
    app[name] = fn.bind(app);
  });
  app.showToast = (message) => { app.toast = message; };
  return app;
}

test('pairsToObject 过滤空字段名并保留表达式值', () => {
  const app = createEditorApp();
  const result = app.pairsToObject([
    { uid: 'a', key: ' goods ', value: '=row.goods' },
    { uid: 'b', key: '   ', value: 'ignored' },
    { uid: 'c', key: 'qty', value: '1' }
  ]);
  assert.deepEqual(result, { goods: '=row.goods', qty: '1' });
});

test('actionFromJson 按动作类型映射 match / sets / data 为键值对', () => {
  const app = createEditorApp();

  const query = app.actionFromJson({
    type: 'query', templateCode: 'STOCK', as: 'stock',
    match: { goods: '=row.goods' }
  });
  assert.equal(query.type, 'query');
  assert.equal(query.templateCode, 'STOCK');
  assert.equal(query.alias, 'stock');
  assert.deepEqual(query.pairs.map(p => [p.key, p.value]), [['goods', '=row.goods']]);

  const update = app.actionFromJson({ type: 'update', target: 'stock', sets: { qty: '1' } });
  assert.equal(update.target, 'stock');
  assert.deepEqual(update.pairs.map(p => [p.key, p.value]), [['qty', '1']]);

  const create = app.actionFromJson({ type: 'create', templateCode: 'X', data: { goods: 'A4' } });
  assert.equal(create.templateCode, 'X');
  assert.deepEqual(create.pairs.map(p => [p.key, p.value]), [['goods', 'A4']]);
});

test('parseRule 解析循环、查询、断言与更新动作', () => {
  const app = createEditorApp();
  const editor = app.parseRule(SEED_RULE);

  assert.equal(editor.ruleId, 4);
  assert.equal(editor.loopOver, 'details.items');
  assert.equal(editor.loopAs, 'row');
  assert.equal(editor.advanced, false);
  assert.equal(editor.actions.length, 4);

  assert.equal(editor.actions[0].type, 'query');
  assert.equal(editor.actions[0].alias, 'stock');
  assert.deepEqual(
    editor.actions[0].pairs.map(p => [p.key, p.value]),
    [['goods', '=row.goods'], ['warehouse', '=master.warehouse']]);

  assert.equal(editor.actions[1].type, 'assert');
  assert.equal(editor.actions[1].expr, 'stock != nil');
  assert.equal(editor.actions[1].message, '未找到库存');

  assert.equal(editor.actions[3].type, 'update');
  assert.deepEqual(editor.actions[3].pairs.map(p => [p.key, p.value]),
    [['qty', 'stock.qty - row.qty']]);
});

test('parseRule 支持条件为 JSON 包装或裸表达式', () => {
  const app = createEditorApp();

  const wrapped = app.parseRule({
    ...SEED_RULE, triggerCondition: '{"condition":"master.warehouse != nil"}'
  });
  assert.equal(wrapped.condition, 'master.warehouse != nil');

  const raw = app.parseRule({
    ...SEED_RULE, triggerCondition: "master.warehouse == '上海仓'"
  });
  assert.equal(raw.condition, "master.warehouse == '上海仓'");
});

test('parseRule 对非法 actionList 降级为空动作列表', () => {
  const app = createEditorApp();
  const editor = app.parseRule({ ...SEED_RULE, actionList: '{not-json' });
  assert.deepEqual(editor.actions, []);
  assert.equal(editor.loopOver, '');
});

test('buildRuleConfig 将可视化模型还原为引擎 JSON', () => {
  const app = createEditorApp();
  app.ruleEditor = app.parseRule(SEED_RULE);

  const config = app.buildRuleConfig();

  assert.deepEqual(config.loop, { over: 'details.items', as: 'row' });
  assert.equal(config.actions.length, 4);
  assert.deepEqual(config.actions[0], {
    type: 'query', templateCode: 'STOCK', as: 'stock',
    match: { goods: '=row.goods', warehouse: '=master.warehouse' }
  });
  assert.deepEqual(config.actions[3], {
    type: 'update', target: 'stock', sets: { qty: 'stock.qty - row.qty' }
  });
});

test('buildRuleConfig 无循环时省略 loop，并输出 assign / delete 字段', () => {
  const app = createEditorApp();
  app.ruleEditor = {
    loopOver: '',
    loopAs: 'row',
    actions: [
      { uid: 'u1', type: 'assign', field: 'totalAmount', expr: 'row.qty * 10' },
      { uid: 'u2', type: 'delete', target: 'stock' }
    ]
  };

  const config = app.buildRuleConfig();

  assert.equal(Object.prototype.hasOwnProperty.call(config, 'loop'), false);
  assert.deepEqual(config.actions[0],
    { type: 'assign', field: 'totalAmount', expr: 'row.qty * 10' });
  assert.deepEqual(config.actions[1], { type: 'delete', target: 'stock' });
});

test('parseRule 后再 buildRuleConfig 语义往返一致', () => {
  const app = createEditorApp();
  const original = JSON.parse(SEED_RULE.actionList);
  app.ruleEditor = app.parseRule(SEED_RULE);

  assert.deepEqual(app.buildRuleConfig(), original);
});

test('applyConfigToEditor 用原始 JSON 覆盖循环与动作模型', () => {
  const app = createEditorApp();
  app.ruleEditor = app.parseRule(SEED_RULE);

  app.applyConfigToEditor({
    loop: { over: 'details.other', as: 'line' },
    actions: [{ type: 'delete', target: 'stock' }]
  });

  assert.equal(app.ruleEditor.loopOver, 'details.other');
  assert.equal(app.ruleEditor.loopAs, 'line');
  assert.equal(app.ruleEditor.actions.length, 1);
  assert.equal(app.ruleEditor.actions[0].type, 'delete');
  assert.equal(app.ruleEditor.actions[0].target, 'stock');
});

test('高级编辑模式可生成 JSON 并无损切回可视化', () => {
  const app = createEditorApp();
  app.ruleEditor = app.parseRule(SEED_RULE);

  app.toggleAdvanced();
  assert.equal(app.ruleEditor.advanced, true);
  assert.match(app.ruleEditor.rawJson, /"over": "details\.items"/);
  assert.match(app.ruleEditor.rawJson, /"type": "update"/);

  app.toggleAdvanced();
  assert.equal(app.ruleEditor.advanced, false);
  assert.equal(app.ruleEditor.actions.length, 4);
  assert.equal(app.ruleEditor.loopOver, 'details.items');
});

test('高级编辑遇到非法 JSON 时保持编辑态并提示', () => {
  const app = createEditorApp();
  app.ruleEditor = app.parseRule(SEED_RULE);
  app.ruleEditor.advanced = true;
  app.ruleEditor.rawJson = '{bad';

  app.toggleAdvanced();

  assert.equal(app.ruleEditor.advanced, true);
  assert.match(app.toast, /JSON 解析失败/);
});

test('aliasesBefore 只返回当前动作之前声明的查询别名', () => {
  const app = createEditorApp();
  app.ruleEditor = {
    actions: [
      { type: 'query', alias: 'stock' },
      { type: 'assert' },
      { type: 'query', alias: 'supplier' },
      { type: 'update', target: 'stock' }
    ]
  };

  assert.deepEqual(app.aliasesBefore(0), []);
  assert.deepEqual(app.aliasesBefore(2), ['stock']);
  assert.deepEqual(app.aliasesBefore(3), ['stock', 'supplier']);
});

test('ruleSummary 与 eventLabel 输出可读摘要', () => {
  const app = createEditorApp();

  const summary = app.ruleSummary(SEED_RULE);
  assert.match(summary, /循环 details\.items/);
  assert.match(summary, /4 个动作/);
  assert.match(summary, /查询其他模板/);

  assert.equal(app.eventLabel('AFTER_SAVE'), '保存后');
  assert.equal(app.eventLabel('AFTER_DEL'), '删除后');
  assert.equal(app.eventLabel('UNKNOWN'), 'UNKNOWN');
});
