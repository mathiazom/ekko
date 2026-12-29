package main

import (
	"log"
	"net/http"
	"os"
	"time"

	"github.com/pocketbase/pocketbase"

	"github.com/mathiazom/ekko/server/internal/api"
	"github.com/mathiazom/ekko/server/internal/catalog"
	// Registers the schema and settings changes that are applied when the server starts.
	_ "github.com/mathiazom/ekko/server/migrations"
)

const catalogTTL = 10 * time.Minute

func main() {
	app := pocketbase.New()

	service := catalog.NewService(feedSources(), feedClient(), catalogTTL)

	api.Register(app, service)

	if err := app.Start(); err != nil {
		log.Fatal(err)
	}
}

// feedSources reads the private feed addresses from the environment (see docs/server.md).
func feedSources() []catalog.Source {
	return []catalog.Source{
		{Era: catalog.EraRR, URL: requiredFeedURL("EKKO_FEED_RR")},
		{Era: catalog.EraPapaya, URL: requiredFeedURL("EKKO_FEED_PAPAYA")},
	}
}

func requiredFeedURL(name string) string {
	value := os.Getenv(name)
	if value == "" {
		log.Fatalf("%s is not set", name)
	}
	if err := catalog.CheckFeedURL(value); err != nil {
		// The value is not logged: it can hold a secret.
		log.Fatalf("%s is not a usable feed address: %v", name, err)
	}
	return value
}

// feedClient also understands file:// URLs, so development can point at saved feeds.
func feedClient() *http.Client {
	transport := http.DefaultTransport.(*http.Transport).Clone()
	transport.RegisterProtocol("file", http.NewFileTransport(http.Dir("/")))
	return &http.Client{Transport: transport, Timeout: 30 * time.Second}
}
