/** @type {import('tailwindcss').Config} */
module.exports = {
    darkMode: ['class', '[data-bs-theme="dark"]'],
    content: ['./public/index.html', './src/**/*.{vue,js,ts,jsx,tsx}'],
    corePlugins: {
        preflight: false
    },
    theme: {
        extend: {
            fontFamily: {
                sans: ['"Manrope Variable"', 'sans-serif'],
                mono: ['"IBM Plex Mono"', 'monospace']
            },
            colors: {
                border: 'oklch(var(--border))',
                input: 'oklch(var(--input))',
                ring: 'oklch(var(--ring))',
                background: 'oklch(var(--background))',
                foreground: 'oklch(var(--foreground))',
                primary: {
                    DEFAULT: 'oklch(var(--primary))',
                    foreground: 'oklch(var(--primary-foreground))'
                },
                secondary: {
                    DEFAULT: 'oklch(var(--secondary))',
                    foreground: 'oklch(var(--secondary-foreground))'
                },
                destructive: {
                    DEFAULT: 'oklch(var(--destructive) / <alpha-value>)',
                    foreground: 'oklch(var(--destructive-foreground))'
                },
                muted: {
                    DEFAULT: 'oklch(var(--muted))',
                    foreground: 'oklch(var(--muted-foreground))'
                },
                accent: {
                    DEFAULT: 'oklch(var(--accent))',
                    foreground: 'oklch(var(--accent-foreground))'
                },
                card: {
                    DEFAULT: 'oklch(var(--card))',
                    foreground: 'oklch(var(--card-foreground))'
                }
            },
            borderRadius: {
                xl: 'calc(var(--radius) + 4px)',
                lg: 'var(--radius)',
                md: 'calc(var(--radius) - 4px)',
                sm: 'calc(var(--radius) - 8px)'
            },
            boxShadow: {
                xs: '0 1px 2px 0 oklch(0.25 0.02 150 / 0.05)'
            }
        }
    },
    plugins: []
};
