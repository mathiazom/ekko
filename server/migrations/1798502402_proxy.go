// Package migrations holds the server's schema and settings changes. PocketBase applies the new
// ones, in file name order, when the server starts.
package migrations

import (
	"github.com/pocketbase/pocketbase/core"
	m "github.com/pocketbase/pocketbase/migrations"
)

func init() {
	m.Register(func(app core.App) error {
		settings := app.Settings()
		// Guards the password login once the server can be reached from the internet.
		settings.RateLimits.Enabled = true
		// Without this every request seems to come from the reverse proxy and shares one limit.
		// The header can be trusted only because the container publishes no ports.
		settings.TrustedProxy.Headers = []string{"X-Real-IP"}
		return app.Save(settings)
	}, nil)
}
