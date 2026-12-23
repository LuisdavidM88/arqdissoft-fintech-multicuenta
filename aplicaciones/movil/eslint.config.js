const expo = require('eslint-config-expo/flat');

module.exports = [{ ignores: ['dist/*', '.expo/*', 'src/api/contrato.ts'] }, ...expo, { rules: { 'import/namespace': 'off' } }]; // TypeScript ya lo revisa
