# NoScamBro overview page

A single page where a visitor pastes a recruiter message and sees which job-scam rules it trips. It imports the rules from `../frontend/src/demo/rules.ts` (the app's browser copy of the server's `ScamDetector`), so there is no third copy to keep in step. Everything runs in the browser. Built with Vite, React and Framer Motion.

```bash
npm ci
npm run dev       # local development
npm test          # needs Node 22.18 or newer, which can run the imported TypeScript
npm run build     # output in dist/
```

## Publish it

1. In the repository, open Settings, then Pages, and set the source to "GitHub Actions".
2. Open the Actions tab and run "Deploy overview page".

The page will be at `https://nayeemshaik29.github.io/fresherpilot/`.
