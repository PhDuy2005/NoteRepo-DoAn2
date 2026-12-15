const fs = require('node:fs');
const path = require('node:path');
const src = path.resolve(__dirname, '../../../../FE/src');

function files(target) {
  if (fs.statSync(target).isDirectory()) {
    return fs.readdirSync(target, { withFileTypes: true })
      .filter(entry => !entry.isSymbolicLink() && !['node_modules', 'dist', '.git'].includes(entry.name))
      .flatMap(entry => files(path.join(target, entry.name)));
  }
  return /\.(css|vue)$/i.test(target) ? [target] : [];
}

function read(file) {
  const source = fs.readFileSync(file, 'utf8');
  const styles = /\.vue$/i.test(file)
    ? source.replace(/(<style\b[^>]*>[\s\S]*?<\/style>)|[^<]+|</gi, (part, style) => style || part.replace(/[^\n]/g, ' '))
    : source;
  return styles.replace(/\/\*[\s\S]*?\*\//g, part => part.replace(/[^\n]/g, ' '));
}

function names(css) {
  return [...css.matchAll(/(?:^|[;{])\s*(--[\w-]+)\s*:/gm)].map(match => match[1]);
}

try {
  const globals = ['tokens.css', 'base.css'].flatMap(file => names(read(path.join(src, 'styles', file))));
  const args = process.argv.slice(2);
  const targets = new Set((args.length ? args : [src]).flatMap(arg => files(path.resolve(arg))));
  if (!targets.size) throw new Error('No Vue or CSS files found');
  let missing = 0;
  for (const file of targets) {
    const css = read(file);
    const declared = new Set([...globals, ...names(css)]);
    for (const match of css.matchAll(/\bvar\(\s*(--[\w-]+)\s*([,)])/g)) {
      if (declared.has(match[1])) continue;
      const line = css.slice(0, match.index).split('\n').length;
      const fallback = match[2] === ',';
      console.log('%s:%d %s %s', path.relative(process.cwd(), file), line, match[1], fallback ? 'fallback' : 'unresolved');
      if (!fallback) missing++;
    }
  }
  console.log('%d files, %d unresolved references without fallback', targets.size, missing);
  process.exitCode = missing ? 1 : 0;
} catch (error) {
  console.error(error.message);
  process.exitCode = 2;
}
