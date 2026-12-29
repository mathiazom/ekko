package api_test

import (
	"encoding/json"
	"net/http"
	"strings"
	"testing"
	"time"

	"github.com/pocketbase/pocketbase/core"
	"github.com/pocketbase/pocketbase/tests"
	"github.com/pocketbase/pocketbase/tools/filesystem"

	"github.com/mathiazom/ekko/server/internal/api"
	_ "github.com/mathiazom/ekko/server/migrations"
)

const (
	username = "lytter"
	password = "a long test password"
	userID   = "listener0000001"
	// A 1×1 transparent PNG.
	pixel = "\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01\x08\x06\x00\x00\x00\x1f\x15\xc4\x89\x00\x00\x00\nIDATx\x9cc\x00\x01\x00\x00\x05\x00\x01\r\n-\xb4\x00\x00\x00\x00IEND\xaeB`\x82"
)

// newApp is a server on an empty data directory with all migrations applied.
func newApp(t testing.TB) *tests.TestApp {
	app, err := tests.NewTestApp(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	api.Register(app, http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		_, _ = w.Write([]byte(`{"episodes":[]}`))
	}))
	return app
}

func addUser(t testing.TB, app core.App) *core.Record {
	users, err := app.FindCollectionByNameOrId("users")
	if err != nil {
		t.Fatal(err)
	}
	user := core.NewRecord(users)
	user.Id = userID
	user.Set("username", username)
	user.SetPassword(password)
	if err := app.Save(user); err != nil {
		t.Fatalf("a user with only a username and a password should be valid: %v", err)
	}
	return user
}

// signedIn returns the headers of a request from the user.
func signedIn(t testing.TB, app core.App, headers map[string]string) {
	token, err := addUser(t, app).NewAuthToken()
	if err != nil {
		t.Fatal(err)
	}
	headers["Authorization"] = token
}

func addPhoto(t testing.TB, app core.App) {
	photos, err := app.FindCollectionByNameOrId("photos")
	if err != nil {
		t.Fatal(err)
	}
	file, err := filesystem.NewFileFromBytes([]byte(pixel), "studio.png")
	if err != nil {
		t.Fatal(err)
	}
	photo := core.NewRecord(photos)
	photo.Set("file", file)
	if err := app.Save(photo); err != nil {
		t.Fatal(err)
	}
}

func TestCatalogNeedsALogin(t *testing.T) {
	(&tests.ApiScenario{
		Name:            "without a token",
		Method:          http.MethodGet,
		URL:             "/api/catalog",
		TestAppFactory:  newApp,
		ExpectedStatus:  http.StatusUnauthorized,
		ExpectedContent: []string{`"status":401`},
	}).Test(t)

	headers := map[string]string{}
	(&tests.ApiScenario{
		Name:           "with the user's token",
		Method:         http.MethodGet,
		URL:            "/api/catalog",
		Headers:        headers,
		TestAppFactory: newApp,
		BeforeTestFunc: func(t testing.TB, app *tests.TestApp, _ *core.ServeEvent) {
			signedIn(t, app, headers)
		},
		ExpectedStatus:  http.StatusOK,
		ExpectedContent: []string{`"episodes"`},
	}).Test(t)
}

func TestNobodyCanSignUp(t *testing.T) {
	(&tests.ApiScenario{
		Name:   "anonymous sign-up",
		Method: http.MethodPost,
		URL:    "/api/collections/users/records",
		Body: strings.NewReader(`{"username":"stranger","email":"stranger@example.test",
			"password":"a long test password","passwordConfirm":"a long test password"}`),
		TestAppFactory:  newApp,
		ExpectedStatus:  http.StatusForbidden,
		ExpectedContent: []string{`"status":403`},
	}).Test(t)
}

func TestSigningInWithAUsername(t *testing.T) {
	body, err := json.Marshal(map[string]string{"identity": username, "password": password})
	if err != nil {
		t.Fatal(err)
	}
	(&tests.ApiScenario{
		Name:           "username and password",
		Method:         http.MethodPost,
		URL:            "/api/collections/users/auth-with-password",
		Body:           strings.NewReader(string(body)),
		TestAppFactory: newApp,
		BeforeTestFunc: func(t testing.TB, app *tests.TestApp, _ *core.ServeEvent) {
			addUser(t, app)
		},
		ExpectedStatus:  http.StatusOK,
		ExpectedContent: []string{`"token":`},
	}).Test(t)
}

func TestUsersSettings(t *testing.T) {
	app := newApp(t)
	defer app.Cleanup()
	users, err := app.FindCollectionByNameOrId("users")
	if err != nil {
		t.Fatal(err)
	}

	// Long enough that a phone which has been offline for months is still signed in.
	if got, want := users.AuthToken.DurationTime(), 180*24*time.Hour; got != want {
		t.Errorf("token lifetime = %v, want %v", got, want)
	}
	if got := users.PasswordAuth.IdentityFields; len(got) != 1 || got[0] != "username" {
		t.Errorf("identity fields = %v, want only username", got)
	}
	if users.AuthAlert.Enabled {
		t.Error("login alerts are on, but there is no mail server")
	}
}

func TestOnlyTheUserSeesPhotos(t *testing.T) {
	list := "/api/collections/photos/records"
	withPhoto := func(t testing.TB, app *tests.TestApp, _ *core.ServeEvent) { addPhoto(t, app) }

	// PocketBase may answer a list the caller has no access to with 403 or with an empty list,
	// depending on the rule, so this only checks that the photo is not in it.
	t.Run("anonymous", func(t *testing.T) {
		app := newApp(t)
		defer app.Cleanup()
		addPhoto(t, app)
		photos, err := app.FindCollectionByNameOrId("photos")
		if err != nil {
			t.Fatal(err)
		}
		records, err := app.FindAllRecords(photos)
		if err != nil {
			t.Fatal(err)
		}
		for name, rule := range map[string]*string{"list": photos.ListRule, "view": photos.ViewRule} {
			allowed, err := app.CanAccessRecord(records[0], &core.RequestInfo{}, rule)
			if err != nil {
				t.Fatal(err)
			}
			if allowed {
				t.Errorf("anonymous may %s photos", name)
			}
		}
	})

	headers := map[string]string{}
	(&tests.ApiScenario{
		Name:           "signed in",
		Method:         http.MethodGet,
		URL:            list,
		Headers:        headers,
		TestAppFactory: newApp,
		BeforeTestFunc: func(t testing.TB, app *tests.TestApp, e *core.ServeEvent) {
			withPhoto(t, app, e)
			signedIn(t, app, headers)
		},
		ExpectedStatus:  http.StatusOK,
		ExpectedContent: []string{`"totalItems":1`},
	}).Test(t)
}

func TestPhotosAreChangedOnlyInTheDashboard(t *testing.T) {
	app := newApp(t)
	defer app.Cleanup()
	photos, err := app.FindCollectionByNameOrId("photos")
	if err != nil {
		t.Fatal(err)
	}

	// A nil rule means superusers only.
	if photos.CreateRule != nil || photos.UpdateRule != nil || photos.DeleteRule != nil {
		t.Error("the user can change photos")
	}
	field, ok := photos.Fields.GetByName("file").(*core.FileField)
	if !ok {
		t.Fatal("photos has no file field named file")
	}
	// A protected file needs a short-lived token in its address, which defeats caching.
	if field.Protected {
		t.Error("the photo files are protected")
	}
}

// A stolen token must not be able to change the password or remove the account.
func TestTheUserCannotChangeTheAccount(t *testing.T) {
	for _, request := range []struct{ name, method, body string }{
		{"update", http.MethodPatch, `{"username":"taken-over"}`},
		{"delete", http.MethodDelete, ""},
	} {
		headers := map[string]string{}
		scenario := &tests.ApiScenario{
			Name:            request.name,
			Method:          request.method,
			Body:            strings.NewReader(request.body),
			Headers:         headers,
			TestAppFactory:  newApp,
			ExpectedStatus:  http.StatusForbidden,
			ExpectedContent: []string{`"status":403`},
		}
		scenario.URL = "/api/collections/users/records/" + userID
		scenario.BeforeTestFunc = func(t testing.TB, app *tests.TestApp, _ *core.ServeEvent) {
			signedIn(t, app, headers)
		}
		scenario.Test(t)
	}
}
