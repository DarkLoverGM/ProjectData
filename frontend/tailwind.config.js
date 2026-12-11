/** @type {import('tailwindcss').Config} */
const plugin = require('tailwindcss/plugin');

function withOpacity(variableName) {
  return ({ opacityValue }) => {
    if (opacityValue !== undefined) {
      return `color-mix(in srgb, var(${variableName}) calc(${opacityValue} * 100%), transparent)`;
    }
    return `var(${variableName})`;
  };
}

module.exports = {
  content: [
    "./src/**/*.{js,jsx,ts,tsx}",
    "./public/index.html",
  ],
  darkMode: ['class', '.dark-mode'],
  theme: {
    extend: {
      fontFamily: {
        sans: ['"Plus Jakarta Sans"', 'Inter', 'system-ui', 'sans-serif'],
        headline: ['"Plus Jakarta Sans"', 'Inter', 'system-ui', 'sans-serif'],
        body: ['"Plus Jakarta Sans"', 'Inter', 'system-ui', 'sans-serif'],
        mono: ['"JetBrains Mono"', 'ui-monospace', 'SFMono-Regular', 'monospace'],
      },
      colors: {
        // Legacy semantic tokens mapped to Vortex palette
        app: withOpacity('--app-bg'),
        'surface-1': withOpacity('--surface-1'),
        'surface-2': withOpacity('--surface-2'),
        'surface-3': withOpacity('--surface-3'),
        fg: withOpacity('--text-1'),
        'fg-2': withOpacity('--text-2'),
        'fg-3': withOpacity('--text-3'),
        'fg-4': withOpacity('--text-4'),

        // Vortex Stream Material-3 tonal tokens
        surface: withOpacity('--v-surface'),
        'surface-dim': withOpacity('--v-surface-dim'),
        'surface-bright': withOpacity('--v-surface-bright'),
        'surface-container-lowest': withOpacity('--v-surface-lowest'),
        'surface-container-low': withOpacity('--v-surface-low'),
        'surface-container': withOpacity('--v-surface-container'),
        'surface-container-high': withOpacity('--v-surface-high'),
        'surface-container-highest': withOpacity('--v-surface-highest'),
        'on-surface': withOpacity('--v-on-surface'),
        'on-surface-variant': withOpacity('--v-on-surface-variant'),
        outline: withOpacity('--v-outline'),
        'outline-variant': withOpacity('--v-outline-variant'),

        primary: withOpacity('--v-primary'),
        'on-primary': withOpacity('--v-on-primary'),
        'primary-container': withOpacity('--v-primary-container'),
        'on-primary-container': withOpacity('--v-on-primary-container'),
        'primary-fixed': withOpacity('--v-primary-fixed'),
        'primary-fixed-dim': withOpacity('--v-primary-fixed-dim'),

        secondary: withOpacity('--v-secondary'),
        'on-secondary': withOpacity('--v-on-secondary'),
        'secondary-container': withOpacity('--v-secondary-container'),
        'on-secondary-container': withOpacity('--v-on-secondary-container'),

        tertiary: withOpacity('--v-tertiary'),
        'on-tertiary': withOpacity('--v-on-tertiary'),
        'tertiary-container': withOpacity('--v-tertiary-container'),
        'on-tertiary-container': withOpacity('--v-on-tertiary-container'),

        error: withOpacity('--v-error'),
        'error-container': withOpacity('--v-error-container'),
      },
    },
  },
  plugins: [
    plugin(function ({ addVariant }) {
      addVariant('dark-mode', [
        '&:where(.dark-mode, .dark-mode *)',
        ':where(.dark-mode, .dark-mode *) &',
      ]);
    }),
  ],
};
