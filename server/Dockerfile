FROM oven/bun:1.4-alpine AS build
WORKDIR /app
COPY src ./src
RUN bun build src/index.ts --compile --minify --outfile /skhron && mkdir /photos

FROM alpine:3.22
COPY --from=build /usr/lib/libstdc++.so.6 /usr/lib/libgcc_s.so.1 /usr/lib/
COPY --from=build --chown=1000:1000 /photos /photos
COPY --from=build /skhron /usr/local/bin/skhron
USER 1000:1000
ENV PORT=8080 PHOTOS_DIR=/photos
EXPOSE 8080
CMD ["skhron"]
