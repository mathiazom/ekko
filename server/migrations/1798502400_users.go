package migrations

import (
	"time"

	"github.com/pocketbase/pocketbase/core"
	m "github.com/pocketbase/pocketbase/migrations"
)

// Long enough for a phone that has been offline for months to still be signed in.
const tokenLifetime = 180 * 24 * time.Hour

// The one user signs in with a username and password; see docs/server.md#auth.
func init() {
	m.Register(func(app core.App) error {
		collection, err := app.FindCollectionByNameOrId("users")
		if err != nil {
			return err
		}
		// A nil rule means superusers only: a stolen token cannot change or remove the account.
		collection.CreateRule = nil
		collection.UpdateRule = nil
		collection.DeleteRule = nil
		collection.Fields.Add(&core.TextField{
			Name:     "username",
			Required: true,
		})
		collection.AddIndex("idx_users_username", true, "username", "")
		collection.Fields.GetByName("email").(*core.EmailField).Required = false
		collection.PasswordAuth.IdentityFields = []string{"username"}
		collection.AuthAlert.Enabled = false
		collection.AuthToken.Duration = int64(tokenLifetime.Seconds())
		return app.Save(collection)
	}, nil)
}
