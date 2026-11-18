const defaultTheme = require('tailwindcss/defaultTheme');

/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ['./index.html', './src/**/*.{vue,js,ts,jsx,tsx}'],
  theme: {
    extend: {
      fontFamily: {
        poppins: ['Poppins', ...defaultTheme.fontFamily.sans],
        primary: ['Inter', 'sans-serif'],
      },
      colors: {
        primary: {
          400: '#00E0F3',
          500: '#00c4fd',
        },
        dark: '#333333',
        border: '#E5E7EB',
        background: '#F9FAFB',
        foreground: '#FFFFFF',
      },
    },
  },
  plugins: [require('@tailwindcss/forms')],
};