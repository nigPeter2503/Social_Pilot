const fs = require('fs');
const path = require('path');
const { spawnSync } = require('child_process');
const { DatabaseSync } = require('node:sqlite');
const root = path.resolve(__dirname, '../../../..');
const schemaPath = 'android/app/schemas/com.socialpilot.app.data.local.AppDatabase/';
const load = n => JSON.parse(fs.readFileSync(path.join(root, schemaPath, n + '.json'))).database;
const before = load(6), after = load(7);
function assert(condition, message) { if (!condition) throw Error(message); }
assert(before.entities.length === 14 && after.entities.length === 18, 'Root/table counts');
for (const table of before.entities) {
  assert(JSON.stringify(table) === JSON.stringify(after.entities.find(t => t.tableName === table.tableName)), 'Changed root: ' + table.tableName);
}
for (let n = 1; n <= 6; n++) {
  const ref = spawnSync('git', ['show', 'b5dc95fee71c52e07222c64a8a8c05cc401e19b1:' + schemaPath + n + '.json'], { cwd: root, encoding: 'utf8' });
  assert(ref.status === 0, 'Cannot read baseline export ' + n);
  assert(ref.stdout.replace(/\r\n/g, '\n') === fs.readFileSync(path.join(root, schemaPath, n + '.json'), 'utf8').replace(/\r\n/g, '\n'), 'Changed export ' + n);
}
function fresh(schema) {
  const db = new DatabaseSync(':memory:'); db.exec('PRAGMA foreign_keys=ON');
  for (const table of schema.entities) {
    const expand = sql => sql.replaceAll('${TABLE_NAME}', table.tableName);
    db.exec(expand(table.createSql));
    for (const index of table.indices || []) db.exec(expand(index.createSql));
  }
  return db;
}
const migrated = fresh(before), expected = fresh(after);
const source = fs.readFileSync(path.join(root, 'android/app/src/main/java/com/socialpilot/app/data/local/snapshot/SnapshotSchema.java'), 'utf8');
for (const call of source.matchAll(/db\.execSQL\(([\s\S]*?)\);/g)) {
  migrated.exec([...call[1].matchAll(/"(?:\\.|[^"\\])*"/g)].map(m => JSON.parse(m[0])).join(''));
}
function signature(db) {
  return after.entities.map(t => ({ table: t.tableName,
    columns: db.prepare('PRAGMA table_info(' + t.tableName + ')').all(),
    fks: db.prepare('PRAGMA foreign_key_list(' + t.tableName + ')').all().sort((a,b) => a.table.localeCompare(b.table)),
    indexes: db.prepare('PRAGMA index_list(' + t.tableName + ')').all().map(i => ({ name: i.name, unique: i.unique,
      columns: db.prepare('PRAGMA index_info(' + i.name + ')').all().map(c => c.name) })).sort((a,b) => a.name.localeCompare(b.name)) }));
}
assert(JSON.stringify(signature(migrated)) === JSON.stringify(signature(expected)), 'DDL differs from fresh export');
assert(migrated.prepare('PRAGMA foreign_key_check').all().length === 0, 'FK violations');
const result = { baseline: 'b5dc95fee71c52e07222c64a8a8c05cc401e19b1', productionVersion: 7,
  rootsRetainedExactly: 14, tableCount: 18, exports1Through6Unchanged: true,
  productionMigrationDdlEqualsFreshExport: true, fixtureOnly: true,
  deviceBuilderVerification: 'See api23.txt and api36.txt; this SQLite check is supplementary.' };
fs.writeFileSync(path.join(__dirname, 'schema-summary.json'), JSON.stringify(result, null, 2) + '\n');
console.log(JSON.stringify(result, null, 2));
migrated.close(); expected.close();
