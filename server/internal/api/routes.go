// Package api adds ekko's own routes to PocketBase.
package api

import (
	"net/http"

	"github.com/pocketbase/pocketbase/apis"
	"github.com/pocketbase/pocketbase/core"
)

// Register adds the record hooks, and the routes when the app starts serving.
func Register(app core.App, catalog http.Handler) {
	pruneSnapshots(app)

	app.OnServe().BindFunc(func(se *core.ServeEvent) error {
		// The catalog carries the audio addresses, which are private. It is large and repetitive
		// JSON, which compresses well.
		se.Router.GET("/api/catalog", func(e *core.RequestEvent) error {
			catalog.ServeHTTP(e.Response, e.Request)
			return nil
		}).Bind(apis.Gzip(), apis.RequireAuth("users"))

		return se.Next()
	})
}
