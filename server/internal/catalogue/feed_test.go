package catalogue

import (
	"os"
	"strings"
	"testing"
	"time"
)

func TestParseFeed(t *testing.T) {
	file, err := os.Open("../../testdata/papaya-sample.xml")
	if err != nil {
		t.Fatal(err)
	}
	defer file.Close()

	items, err := ParseFeed(file)
	if err != nil {
		t.Fatal(err)
	}
	if len(items) != 4 {
		t.Fatalf("got %d items, want 4", len(items))
	}
	first := items[0]
	if first.GUID != "9001" || first.Title != "22.12.26 - Papaya " {
		t.Errorf("unexpected first item: %+v", first)
	}
	if want := time.Date(2026, 12, 22, 13, 0, 0, 0, time.UTC); !first.PubDate.Equal(want) {
		t.Errorf("pubDate = %v, want %v", first.PubDate, want)
	}
	if first.Duration != 1*time.Hour+2*time.Minute+59*time.Second {
		t.Errorf("duration = %v", first.Duration)
	}
	if got := items[1].Description; got != "Kort fredagsepisode. <3" {
		t.Errorf("entities should be decoded, got %q", got)
	}
}

func TestParseClockDuration(t *testing.T) {
	cases := map[string]time.Duration{
		"01:22:52": 4972 * time.Second,
		"58:12":    3492 * time.Second,
		"3600":     3600 * time.Second,
		"":         0,
		"None":     0,
	}
	for in, want := range cases {
		if got := parseClockDuration(in); got != want {
			t.Errorf("parseClockDuration(%q) = %v, want %v", in, got, want)
		}
	}
}

func TestParseFeedSkipsItemsWithoutAudio(t *testing.T) {
	feed := `<rss><channel><item><title>no audio</title><pubDate>Tue, 22 Dec 2026 13:00:00 GMT</pubDate></item></channel></rss>`
	items, err := ParseFeed(strings.NewReader(feed))
	if err != nil || len(items) != 0 {
		t.Fatalf("items = %v, err = %v", items, err)
	}
}

func TestParseFeedRejectsItemsWithoutGUID(t *testing.T) {
	feed := `<rss><channel><item><title>no guid</title><pubDate>Tue, 22 Dec 2026 13:00:00 GMT</pubDate><enclosure url="https://audio.example.test/a.mp3"/></item></channel></rss>`
	if _, err := ParseFeed(strings.NewReader(feed)); err == nil {
		t.Fatal("expected an error for an item without a guid")
	}
}
