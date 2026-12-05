import { existsSync, readFileSync } from 'node:fs';
import { registerHooks } from 'node:module';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { transformSync } from 'esbuild';

registerHooks({
  resolve(specifier, context, nextResolve) {
    if ((specifier.startsWith('./') || specifier.startsWith('../')) && context.parentURL) {
      const parentDir = path.dirname(fileURLToPath(context.parentURL));
      const basePath = path.resolve(parentDir, specifier);
      if (!path.extname(basePath)) {
        if (existsSync(`${basePath}.jsx`)) {
          return { url: pathToFileURL(`${basePath}.jsx`).href, shortCircuit: true };
        }
        if (existsSync(`${basePath}.js`)) {
          return { url: pathToFileURL(`${basePath}.js`).href, shortCircuit: true };
        }
      }
    }
    return nextResolve(specifier, context);
  },

  load(url, context, nextLoad) {
    if (url.endsWith('.jsx')) {
      const source = readFileSync(fileURLToPath(url), 'utf8');
      const result = transformSync(source, {
        loader: 'jsx',
        jsx: 'automatic',
        format: 'esm',
        sourcefile: fileURLToPath(url),
      });
      return {
        format: 'module',
        source: result.code,
        shortCircuit: true,
      };
    }
    return nextLoad(url, context);
  },
});
