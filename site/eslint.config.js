import js from '@eslint/js';
import { defineConfig } from 'eslint/config';
import prettier from 'eslint-config-prettier';
import astro from 'eslint-plugin-astro';
import globals from 'globals';
import ts from 'typescript-eslint';

export default defineConfig(
	{ ignores: ['.astro/', 'dist/', 'node_modules/', 'playwright-report/', 'test-results/'] },
	{ linterOptions: { reportUnusedDisableDirectives: 'error' } },
	js.configs.recommended,
	ts.configs.strictTypeChecked,
	ts.configs.stylisticTypeChecked,
	astro.configs.recommended,
	prettier,
	{
		languageOptions: {
			globals: { ...globals.browser },
			parserOptions: { projectService: true, tsconfigRootDir: import.meta.dirname, extraFileExtensions: ['.astro'] }
		},
		rules: {
			eqeqeq: ['error', 'always'],
			complexity: ['error', 12],
			'max-depth': ['error', 3],
			'max-lines': ['error', { max: 300, skipBlankLines: true, skipComments: true }],
			'no-console': 'error',
			'no-eval': 'error',
			'no-implicit-coercion': 'error',
			'no-param-reassign': 'error',
			'object-shorthand': 'error',
			'@typescript-eslint/consistent-type-imports': 'error',
			// TypeScript asks for brackets on index signatures.
			'@typescript-eslint/dot-notation': ['error', { allowIndexSignaturePropertyAccess: true }],
			'@typescript-eslint/explicit-module-boundary-types': 'error',
			'@typescript-eslint/no-non-null-assertion': 'error',
			'@typescript-eslint/restrict-template-expressions': ['error', { allowNumber: true }],
			'@typescript-eslint/switch-exhaustiveness-check': 'error'
		}
	},
	{ files: ['**/*.astro', '**/*.astro/*', '*.config.*'], extends: [ts.configs.disableTypeChecked] },
	{ files: ['*.config.*'], languageOptions: { globals: globals.node } }
);
