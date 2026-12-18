This is a [Next.js](https://nextjs.org) project bootstrapped with [`create-next-app`](https://nextjs.org/docs/app/api-reference/cli/create-next-app).

## Getting Started

First, run the development server:

```bash
npm run dev
# or
yarn dev
# or
pnpm dev
# or
bun dev
```

Open [http://localhost:3000](http://localhost:3000) with your browser to see the result.

You can start editing the page by modifying `app/page.tsx`. The page auto-updates as you edit the file.

## Backend API

Local development uses `http://localhost:8087/api/v1` by default. For deployment, configure `NEXT_PUBLIC_API_BASE_URL` as `https://auralife-eyo6.onrender.com/api/v1` in the frontend host and rebuild. Use the API base URL, not the backend's Swagger UI URL.

The frontend keeps the short-lived access token in tab-scoped `sessionStorage` and refreshes it up to 60 seconds before expiry. The refresh token is never read by JavaScript; the backend sends it as an HttpOnly cookie. Authenticated requests share refresh work across the tab, coordinate refreshes across tabs with the Web Locks API, and retry once after a 401. A refresh session that is genuinely invalid or expired requires signing in again.

## Customer portal

Registered customers use `/login` and are redirected to the separate `/portal` workspace. Sign-in accepts the registered email or mobile number with the existing password; portal API access requires the `CUSTOMER` role and the backend derives customer ownership from the verified access-token subject. The portal includes profile correction requests, cases, bookings, sessions, progress, approved documents, payment history, multilingual text feedback, notifications, and support. Voice recording remains on `/feedback`.

The portal does not expose private healer notes or unapproved session reports. Documents are downloaded through authenticated customer endpoints, and cancellation/reschedule actions submit requests without changing bookings. OTP delivery and online payment initiation are not configured.

This project uses [`next/font`](https://nextjs.org/docs/app/building-your-application/optimizing/fonts) to automatically optimize and load [Geist](https://vercel.com/font), a new font family for Vercel.

## Themes

The shared `ThemeProvider` uses the design tokens in `src/app/themes.ts` to offer AuraLife Sage (default), Nature Zen, Spiritual Aura, Modern Luxury, Pure Wellness, Earth Harmony, Cosmic Energy, and Night Dark Mode. The theme selector is available in the public header, authentication pages, and admin workspace; theme changes apply immediately and persist in `localStorage` under `auralife-theme`. A before-interactive bootstrap applies saved tokens before the page is painted.

Administrators can choose a default and enable or disable available themes from **Admin → Theme settings**. Because no backend theme-preference endpoint exists, these settings are stored in the current browser under `auralife-theme-settings`; visitors' own saved preference takes precedence over that browser's default.

## Learn More

To learn more about Next.js, take a look at the following resources:

- [Next.js Documentation](https://nextjs.org/docs) - learn about Next.js features and API.
- [Learn Next.js](https://nextjs.org/learn) - an interactive Next.js tutorial.

You can check out [the Next.js GitHub repository](https://github.com/vercel/next.js) - your feedback and contributions are welcome!

## Deploy on Vercel

The easiest way to deploy your Next.js app is to use the [Vercel Platform](https://vercel.com/new?utm_medium=default-template&filter=next.js&utm_source=create-next-app&utm_campaign=create-next-app-readme) from the creators of Next.js.

Check out our [Next.js deployment documentation](https://nextjs.org/docs/app/building-your-application/deploying) for more details.
