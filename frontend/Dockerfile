# Standalone React SPA + Admin Static UI container (decoupled from API Gateway & Java)

FROM node:24-alpine AS builder
WORKDIR /frontend

COPY package.json ./
RUN --mount=type=cache,target=/root/.npm \
    npm install --no-audit --no-fund --legacy-peer-deps

COPY public ./public
COPY src ./src
COPY tailwind.config.js ./

ENV REACT_APP_API_URL=""
ENV CI=false
RUN npm run build

FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /frontend/build /usr/share/nginx/html

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
