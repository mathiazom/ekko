package api

import "github.com/pocketbase/pocketbase/core"

// How many backups are kept: a month of daily ones.
const snapshotsKept = 30

// pruneSnapshots removes the oldest snapshots as new ones arrive.
func pruneSnapshots(app core.App) {
	app.OnRecordAfterCreateSuccess("snapshots").BindFunc(func(e *core.RecordEvent) error {
		// The new snapshot is stored by now, but an error returned here would tell the app that
		// its upload failed. The next upload prunes again.
		if err := deleteOldSnapshots(e.App); err != nil {
			e.App.Logger().Error("Failed to prune snapshots", "error", err)
		}
		return e.Next()
	})
}

// deleteOldSnapshots removes all but the snapshotsKept newest.
func deleteOldSnapshots(app core.App) error {
	// No limit, and an offset that skips the ones to keep.
	oldSnapshots, err := app.FindRecordsByFilter("snapshots", "", "-created", 0, snapshotsKept)
	if err != nil {
		return err
	}
	for _, oldSnapshot := range oldSnapshots {
		if err := app.Delete(oldSnapshot); err != nil {
			return err
		}
	}
	return nil
}
