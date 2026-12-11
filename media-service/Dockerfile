FROM node:24-alpine

RUN apk add --no-cache ffmpeg

WORKDIR /app
COPY server.js ./server.js
COPY redis-stream.js ./redis-stream.js

ENV PORT=8086
ENV UPLOADS_DIR=/app/server/uploads
ENV NODE_OPTIONS="--max-old-space-size=48"

EXPOSE 8086
CMD ["node", "server.js"]
