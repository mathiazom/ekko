package migrations

import (
	"github.com/pocketbase/pocketbase/core"
	m "github.com/pocketbase/pocketbase/migrations"
	"github.com/pocketbase/pocketbase/tools/types"
)

// A snapshot of years of listening is a few MB; PocketBase's default for a JSON field is 1 MB.
const maxSnapshotBytes = 20 << 20

// Backups of the app's listening data, one record per snapshot (docs/server.md#backup). The
// server does not look inside them.
func init() {
	m.Register(func(app core.App) error {
		collection := core.NewBaseCollection("snapshots")
		collection.Fields.Add(
			&core.JSONField{Name: "data", Required: true, MaxSize: maxSnapshotBytes},
			&core.AutodateField{Name: "created", OnCreate: true},
		)
		// A nil rule means superusers only: the app cannot rewrite or remove a backup.
		collection.ListRule = types.Pointer(signedInRule)
		collection.ViewRule = types.Pointer(signedInRule)
		collection.CreateRule = types.Pointer(signedInRule)
		return app.Save(collection)
	}, nil)
}
