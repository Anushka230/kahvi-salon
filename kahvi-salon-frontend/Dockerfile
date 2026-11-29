# ---- build
FROM node:22-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
# The API URL is baked in at build time (it is public, not a secret).
ARG API_URL=http://localhost:8080/api
ENV API_URL=$API_URL
RUN npm run build:prod

# ---- serve
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/kahvi-salon-frontend/browser /usr/share/nginx/html
EXPOSE 80
