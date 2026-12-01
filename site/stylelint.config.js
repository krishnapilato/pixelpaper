/** @type {import('stylelint').Config} */
export default {
	extends: ['stylelint-config-standard'],
	rules: {
		'color-named': 'never',
		'declaration-no-important': true,
		'max-nesting-depth': 1,
		'selector-max-id': 0
	}
};
