package catalogue

import (
	"net/http"
	"net/http/httptest"
	"os"
	"strings"
	"testing"
	"time"
)

func fixtureServer(t *testing.T, requests *int) *httptest.Server {
	t.Helper()
	files := map[string]string{
		"/rr":     "../../testdata/rr-sample.rss",
		"/papaya": "../../testdata/papaya-sample.xml",
	}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		*requests++
		body, err := os.ReadFile(files[r.URL.Path])
		if err != nil {
			http.NotFound(w, r)
			return
		}
		_, _ = w.Write(body)
	}))
	t.Cleanup(server.Close)
	return server
}

func newTestService(server *httptest.Server, ttl time.Duration) *Service {
	return NewService([]Source{
		{Era: EraRR, URL: server.URL + "/rr"},
		{Era: EraPapaya, URL: server.URL + "/papaya"},
	}, server.Client(), ttl)
}

func get(service *Service, ifNoneMatch string) *httptest.ResponseRecorder {
	request := httptest.NewRequest(http.MethodGet, "/api/catalogue", nil)
	if ifNoneMatch != "" {
		request.Header.Set("If-None-Match", ifNoneMatch)
	}
	recorder := httptest.NewRecorder()
	service.ServeHTTP(recorder, request)
	return recorder
}

func TestServiceAnswers304ForAMatchingETag(t *testing.T) {
	var requests int
	service := newTestService(fixtureServer(t, &requests), time.Minute)

	first := get(service, "")
	if first.Code != http.StatusOK || first.Header().Get("ETag") == "" {
		t.Fatalf("first response: %d, etag %q", first.Code, first.Header().Get("ETag"))
	}
	second := get(service, first.Header().Get("ETag"))
	if second.Code != http.StatusNotModified || second.Body.Len() != 0 {
		t.Errorf("second response: %d with %d bytes, want an empty 304", second.Code, second.Body.Len())
	}
	if requests != 2 {
		t.Errorf("feeds were fetched %d times for 2 requests, want 2 (one fetch per feed, then cached)", requests)
	}
}

func TestServiceServesTheOldCatalogueWhenTheFeedsFail(t *testing.T) {
	var requests int
	server := fixtureServer(t, &requests)
	service := newTestService(server, 0)

	first := get(service, "")
	server.Close()
	second := get(service, "")
	if second.Code != http.StatusOK || second.Body.String() != first.Body.String() {
		t.Errorf("want the previous catalogue, got %d", second.Code)
	}
}

func TestServiceErrorsDoNotLeakFeedURLs(t *testing.T) {
	service := NewService([]Source{{Era: EraRR, URL: "http://127.0.0.1:1/feed?secret=hunter2"}},
		http.DefaultClient, time.Minute)

	_, err := service.snapshot(t.Context())
	if err == nil {
		t.Fatal("expected an error")
	}
	if strings.Contains(err.Error(), "hunter2") {
		t.Errorf("error leaks the secret: %v", err)
	}
}

func TestCheckFeedURL(t *testing.T) {
	cases := []struct {
		name, address string
		ok            bool
	}{
		{"https", "https://feeds.example.test/rr.rss", true},
		{"file, for saved feeds", "file:///data/rr.rss", true},
		{"no scheme", "feeds.example.test/rr.rss", false},
		{"unsupported scheme", "ftp://feeds.example.test/rr.rss", false},
		{"no host", "https:///rr.rss", false},
	}
	for _, c := range cases {
		t.Run(c.name, func(t *testing.T) {
			err := CheckFeedURL(c.address)
			if (err == nil) != c.ok {
				t.Fatalf("CheckFeedURL(%q) = %v, want ok = %v", c.address, err, c.ok)
			}
		})
	}
}

func TestCheckFeedURLNeverRepeatsTheAddress(t *testing.T) {
	err := CheckFeedURL(" https://feeds.example.test/rr.rss?secret=hunter2")
	if err == nil || strings.Contains(err.Error(), "hunter2") {
		t.Fatalf("err = %v, want an error without the address", err)
	}
}
