package main

import (
	"log"
	"net/http"
	"os"
	"time"

	"github.com/pocketbase/pocketbase"
	"github.com/pocketbase/pocketbase/apis"
	"github.com/pocketbase/pocketbase/core"

	"github.com/mathiazom/ekko/server/internal/catalogue"
)

const catalogueTTL = 10 * time.Minute

func main() {
	app := pocketbase.New()

	service := catalogue.NewService(feedSources(), feedClient(), catalogueTTL)

	app.OnServe().BindFunc(func(se *core.ServeEvent) error {
		// The catalogue is large and repetitive JSON, which compresses well.
		se.Router.GET("/api/catalogue", func(e *core.RequestEvent) error {
			service.ServeHTTP(e.Response, e.Request)
			return nil
		}).Bind(apis.Gzip())

		return se.Next()
	})

	if err := app.Start(); err != nil {
		log.Fatal(err)
	}
}

// feedSources reads the private feed addresses from the environment (see docs/server.md).
func feedSources() []catalogue.Source {
	return []catalogue.Source{
		{Era: catalogue.EraRR, URL: requiredFeedURL("EKKO_FEED_RR")},
		{Era: catalogue.EraPapaya, URL: requiredFeedURL("EKKO_FEED_PAPAYA")},
	}
}

func requiredFeedURL(name string) string {
	value := os.Getenv(name)
	if value == "" {
		log.Fatalf("%s is not set", name)
	}
	if err := catalogue.CheckFeedURL(value); err != nil {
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
