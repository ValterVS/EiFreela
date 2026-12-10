FROM node:24-bookworm-slim AS builder
WORKDIR /app
ENV NEXT_TELEMETRY_DISABLED=1
COPY package.json package-lock.json ./
RUN --mount=type=cache,id=eifreela-npm,target=/root/.npm npm ci --prefer-offline --no-audit
COPY . .
ENV BACKEND_ORIGIN=http://backend:8080
RUN --mount=type=cache,id=eifreela-npm,target=/root/.npm npm run build && npm prune --omit=dev --offline --no-audit

FROM node:24-bookworm-slim
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1
COPY --from=builder --chown=node:node /app/package.json ./
COPY --from=builder --chown=node:node /app/node_modules ./node_modules
COPY --from=builder --chown=node:node /app/.next ./.next
COPY --from=builder --chown=node:node /app/next.config.mjs ./
ENV BACKEND_ORIGIN=http://backend:8080
USER node
EXPOSE 3000
CMD ["node", "node_modules/next/dist/bin/next", "start", "--hostname", "0.0.0.0"]
