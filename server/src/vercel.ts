// Vercel (Edge or Node runtime) entry: route every path here, e.g. api/[...all].ts re-exports this.
import worker from './workers.ts';
const env = () => ({ CLERK_ISSUER: process.env.CLERK_ISSUER!, CLERK_PUBLISHABLE_KEY: process.env.CLERK_PUBLISHABLE_KEY, CLERK_AUTHORIZED_PARTIES: process.env.CLERK_AUTHORIZED_PARTIES, SYNC_SECRET: process.env.SYNC_SECRET! });
export const GET = (req: Request) => worker.fetch(req, env());
export const POST = GET, PUT = GET, PATCH = GET, DELETE = GET;
