package catalogue

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"log/slog"
	"net/http"
	"net/url"
	"sync"
	"time"
)

// Source is a feed to fetch. The URL is private: it never appears in logs or errors.
type Source struct {
	Era Era
	URL string
}

// CheckFeedURL says why an address cannot be used as a feed, without repeating it: the address
// can hold a secret, and url.Parse puts it in its own errors.
func CheckFeedURL(address string) error {
	parsed, err := url.Parse(address)
	if err != nil {
		return errors.New("not a valid URL")
	}
	switch parsed.Scheme {
	case "http", "https":
		if parsed.Host == "" {
			return errors.New("no host")
		}
	case "file":
	default:
		return errors.New("the scheme must be http, https or file")
	}
	return nil
}

type snapshot struct {
	body []byte
	etag string
}

// Service fetches the feeds, builds the catalogue and keeps the result in memory for a while.
type Service struct {
	sources []Source
	client  *http.Client
	ttl     time.Duration

	mu        sync.Mutex
	current   *snapshot
	fetchedAt time.Time
}

func NewService(sources []Source, client *http.Client, ttl time.Duration) *Service {
	return &Service{sources: sources, client: client, ttl: ttl}
}

// ServeHTTP answers GET with the catalogue and an ETag; a matching If-None-Match gets 304.
func (s *Service) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	snap, err := s.snapshot(r.Context())
	if err != nil {
		slog.Error("catalogue unavailable", "error", err)
		http.Error(w, "catalogue unavailable", http.StatusBadGateway)
		return
	}
	w.Header().Set("ETag", snap.etag)
	// no-cache means "revalidate with the ETag before reuse", not "don't store".
	w.Header().Set("Cache-Control", "private, no-cache")
	if r.Header.Get("If-None-Match") == snap.etag {
		w.WriteHeader(http.StatusNotModified)
		return
	}
	w.Header().Set("Content-Type", "application/json")
	_, _ = w.Write(snap.body)
}

func (s *Service) snapshot(ctx context.Context) (*snapshot, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.current != nil && time.Since(s.fetchedAt) < s.ttl {
		return s.current, nil
	}
	fresh, err := s.build(ctx)
	if err != nil {
		if s.current != nil {
			slog.Warn("serving the previous catalogue", "error", err)
			return s.current, nil
		}
		return nil, err
	}
	s.current, s.fetchedAt = fresh, time.Now()
	return fresh, nil
}

func (s *Service) build(ctx context.Context) (*snapshot, error) {
	feeds := make([]Feed, 0, len(s.sources))
	for _, source := range s.sources {
		items, err := s.fetch(ctx, source)
		if err != nil {
			return nil, fmt.Errorf("%s feed: %w", source.Era, err)
		}
		feeds = append(feeds, Feed{Era: source.Era, Items: items})
	}
	body, err := json.Marshal(Build(feeds))
	if err != nil {
		return nil, err
	}
	sum := sha256.Sum256(body)
	return &snapshot{body: body, etag: `"` + hex.EncodeToString(sum[:8]) + `"`}, nil
}

func (s *Service) fetch(ctx context.Context, source Source) ([]RawItem, error) {
	request, err := http.NewRequestWithContext(ctx, http.MethodGet, source.URL, nil)
	if err != nil {
		return nil, withoutURL(err)
	}
	response, err := s.client.Do(request)
	if err != nil {
		return nil, withoutURL(err)
	}
	defer response.Body.Close()
	if response.StatusCode != http.StatusOK {
		return nil, fmt.Errorf("unexpected status %s", response.Status)
	}
	return ParseFeed(response.Body)
}

// withoutURL drops the URL that net/http puts in its errors; feed URLs can contain a secret.
func withoutURL(err error) error {
	var urlError *url.Error
	if errors.As(err, &urlError) {
		return urlError.Err
	}
	return err
}
