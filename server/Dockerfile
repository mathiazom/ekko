FROM golang:1.27-alpine AS build
WORKDIR /src
COPY go.mod go.sum ./
RUN go mod download
COPY . .
# PocketBase's SQLite driver is pure Go, so no cgo and a static binary.
RUN CGO_ENABLED=0 go build -o /ekko-server .

FROM alpine:3
# Links the ghcr package to this repository, which is what lets it inherit the repository's visibility.
LABEL org.opencontainers.image.source="https://github.com/mathiazom/ekko"
RUN apk add --no-cache ca-certificates
COPY --from=build /ekko-server /usr/local/bin/ekko-server
EXPOSE 8090
VOLUME /pb_data
CMD ["ekko-server", "serve", "--http=0.0.0.0:8090", "--dir=/pb_data"]
