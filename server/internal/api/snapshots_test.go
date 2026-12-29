package api_test

import (
	"errors"
	"fmt"
	"net/http"
	"strings"
	"testing"
	"time"

	"github.com/pocketbase/pocketbase/core"
	"github.com/pocketbase/pocketbase/tests"
)

const snapshotsURL = "/api/collections/snapshots/records"

// addSnapshot stores a snapshot as if it arrived the given number of days after the first one.
func addSnapshot(t testing.TB, app core.App, id string, day int) *core.Record {
	snapshots, err := app.FindCollectionByNameOrId("snapshots")
	if err != nil {
		t.Fatal(err)
	}
	snapshot := core.NewRecord(snapshots)
	snapshot.Id = id
	snapshot.Set("data", map[string]any{"formatVersion": 1})
	snapshot.SetRaw("created", time.Date(2026, 1, 1, 12, 0, 0, 0, time.UTC).AddDate(0, 0, day))
	if err := app.Save(snapshot); err != nil {
		t.Fatal(err)
	}
	return snapshot
}

func snapshotID(day int) string {
	return fmt.Sprintf("snapshot%07d", day)
}

func TestTheUserCanAddASnapshot(t *testing.T) {
	// Larger than the 1 MB a JSON field takes by default.
	body := `{"data":{"formatVersion":1,"padding":"` + strings.Repeat("x", 2<<20) + `"}}`
	headers := map[string]string{}
	(&tests.ApiScenario{
		Name:           "a large snapshot",
		Method:         http.MethodPost,
		URL:            snapshotsURL,
		Body:           strings.NewReader(body),
		Headers:        headers,
		TestAppFactory: newApp,
		BeforeTestFunc: func(t testing.TB, app *tests.TestApp, _ *core.ServeEvent) {
			signedIn(t, app, headers)
		},
		ExpectedStatus:  http.StatusOK,
		ExpectedContent: []string{`"formatVersion":1`},
	}).Test(t)
}

func TestTheUserCanFetchTheNewestSnapshot(t *testing.T) {
	headers := map[string]string{}
	(&tests.ApiScenario{
		Name:           "the newest of two",
		Method:         http.MethodGet,
		URL:            snapshotsURL + "?sort=-created&perPage=1",
		Headers:        headers,
		TestAppFactory: newApp,
		BeforeTestFunc: func(t testing.TB, app *tests.TestApp, _ *core.ServeEvent) {
			addSnapshot(t, app, snapshotID(1), 1)
			addSnapshot(t, app, snapshotID(2), 2)
			signedIn(t, app, headers)
		},
		ExpectedStatus:     http.StatusOK,
		ExpectedContent:    []string{snapshotID(2)},
		NotExpectedContent: []string{snapshotID(1)},
	}).Test(t)
}

func TestSnapshotsAreOnlyForTheUser(t *testing.T) {
	app := newApp(t)
	defer app.Cleanup()
	snapshot := addSnapshot(t, app, snapshotID(1), 1)
	snapshots := snapshot.Collection()

	rules := map[string]*string{
		"list":   snapshots.ListRule,
		"view":   snapshots.ViewRule,
		"create": snapshots.CreateRule,
	}
	for name, rule := range rules {
		allowed, err := app.CanAccessRecord(snapshot, &core.RequestInfo{}, rule)
		if err != nil {
			t.Fatal(err)
		}
		if allowed {
			t.Errorf("anonymous may %s snapshots", name)
		}
	}
	// A backup the app can rewrite or remove protects less. A nil rule means superusers only.
	if snapshots.UpdateRule != nil || snapshots.DeleteRule != nil {
		t.Error("the user can change or remove snapshots")
	}
}

func TestOnlyTheNewestSnapshotsAreKept(t *testing.T) {
	app := newApp(t)
	defer app.Cleanup()
	for day := 1; day <= 30; day++ {
		addSnapshot(t, app, snapshotID(day), day)
	}
	assertSnapshots(t, app, 30, snapshotID(1))

	addSnapshot(t, app, snapshotID(31), 31)

	assertSnapshots(t, app, 30, snapshotID(2))
}

// assertSnapshots checks how many snapshots are stored and which one is the oldest.
func assertSnapshots(t *testing.T, app core.App, count int, oldestID string) {
	t.Helper()
	records, err := app.FindRecordsByFilter("snapshots", "", "created", 0, 0)
	if err != nil {
		t.Fatal(err)
	}
	if len(records) != count {
		t.Fatalf("%d snapshots are stored, want %d", len(records), count)
	}
	if records[0].Id != oldestID {
		t.Errorf("the oldest snapshot is %s, want %s", records[0].Id, oldestID)
	}
}

// The app would upload the same data again, and again, if a stored snapshot were reported as failed.
func TestAFailedPruningDoesNotFailTheUpload(t *testing.T) {
	headers := map[string]string{}
	(&tests.ApiScenario{
		Name:           "the oldest cannot be deleted",
		Method:         http.MethodPost,
		URL:            snapshotsURL,
		Body:           strings.NewReader(`{"data":{"formatVersion":1}}`),
		Headers:        headers,
		TestAppFactory: newApp,
		BeforeTestFunc: func(t testing.TB, app *tests.TestApp, _ *core.ServeEvent) {
			for day := 1; day <= 30; day++ {
				addSnapshot(t, app, snapshotID(day), day)
			}
			app.OnRecordDelete("snapshots").BindFunc(func(*core.RecordEvent) error {
				return errors.New("the disk is full")
			})
			signedIn(t, app, headers)
		},
		ExpectedStatus:  http.StatusOK,
		ExpectedContent: []string{`"formatVersion":1`},
	}).Test(t)
}
