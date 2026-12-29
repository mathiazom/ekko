package migrations

import (
	"github.com/pocketbase/pocketbase/core"
	m "github.com/pocketbase/pocketbase/migrations"
	"github.com/pocketbase/pocketbase/tools/types"
)

const signedInRule = "@request.auth.id != ''"

// The photos the app shows as artwork. They are uploaded in the dashboard: the create, update
// and delete rules are left nil, which means superusers only.
func init() {
	m.Register(func(app core.App) error {
		collection := core.NewBaseCollection("photos")
		// Not Protected: that would put a short-lived token in each file's address, and the app
		// could not cache the image. The stored name has a random suffix.
		collection.Fields.Add(&core.FileField{
			Name:      "file",
			Required:  true,
			MimeTypes: []string{"image/jpeg", "image/png", "image/webp"},
		})
		collection.ListRule = types.Pointer(signedInRule)
		collection.ViewRule = types.Pointer(signedInRule)
		return app.Save(collection)
	}, nil)
}
