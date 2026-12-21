# Production bundle is built in CI (`npm run build`) so the image only
# packages nginx + the already compiled dist/.
FROM nginx:alpine
COPY dist/optimize-elykia-ui /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

# Entrypoint script: interpolates env.js with runtime environment variables
# (API_URL, GA_MEASUREMENT_ID) before starting nginx.
COPY docker-entrypoint.sh /docker-entrypoint.sh
RUN chmod +x /docker-entrypoint.sh

EXPOSE 80
ENTRYPOINT ["/docker-entrypoint.sh"]
