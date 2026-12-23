package catalogue

import (
	"encoding/xml"
	"fmt"
	"io"
	"strconv"
	"strings"
	"time"
)

// RawItem is one feed item as published, before any normalisation.
type RawItem struct {
	GUID         string
	Title        string
	Description  string
	PubDate      time.Time
	EnclosureURL string
	Duration     time.Duration
}

type Feed struct {
	Era   Era
	Items []RawItem
}

type rssDocument struct {
	Items []rssItem `xml:"channel>item"`
}

type rssItem struct {
	GUID        string `xml:"guid"`
	Title       string `xml:"title"`
	Description string `xml:"description"`
	PubDate     string `xml:"pubDate"`
	Enclosure   struct {
		URL string `xml:"url,attr"`
	} `xml:"enclosure"`
	Duration string `xml:"http://www.itunes.com/dtds/podcast-1.0.dtd duration"`
}

var pubDateLayouts = []string{
	time.RFC1123,
	time.RFC1123Z,
	"Mon, 2 Jan 2006 15:04:05 MST",
	"Mon, 2 Jan 2006 15:04:05 -0700",
}

// ParseFeed reads an RSS 2.0 feed. Items without an enclosure are not episodes and are skipped.
// Errors never include the feed URL, which can hold a secret (see docs/server.md).
func ParseFeed(r io.Reader) ([]RawItem, error) {
	var doc rssDocument
	if err := xml.NewDecoder(r).Decode(&doc); err != nil {
		return nil, fmt.Errorf("decoding feed: %w", err)
	}
	items := make([]RawItem, 0, len(doc.Items))
	for _, raw := range doc.Items {
		if raw.Enclosure.URL == "" {
			continue
		}
		if strings.TrimSpace(raw.GUID) == "" {
			return nil, fmt.Errorf("item %q: no guid, which the episode id is built from", raw.Title)
		}
		published, err := parsePubDate(raw.PubDate)
		if err != nil {
			return nil, fmt.Errorf("item %q: %w", raw.Title, err)
		}
		items = append(items, RawItem{
			GUID:         strings.TrimSpace(raw.GUID),
			Title:        raw.Title,
			Description:  raw.Description,
			PubDate:      published,
			EnclosureURL: raw.Enclosure.URL,
			Duration:     parseClockDuration(raw.Duration),
		})
	}
	return items, nil
}

func parsePubDate(s string) (time.Time, error) {
	s = strings.TrimSpace(s)
	for _, layout := range pubDateLayouts {
		if t, err := time.Parse(layout, s); err == nil {
			return t, nil
		}
	}
	return time.Time{}, fmt.Errorf("unrecognised pubDate %q", s)
}

// parseClockDuration reads itunes:duration, which is "HH:MM:SS", "MM:SS" or plain seconds.
// Anything else counts as unknown (0).
func parseClockDuration(s string) time.Duration {
	s = strings.TrimSpace(s)
	if s == "" {
		return 0
	}
	seconds := 0
	for _, part := range strings.Split(s, ":") {
		n, err := strconv.Atoi(part)
		if err != nil {
			return 0
		}
		seconds = seconds*60 + n
	}
	return time.Duration(seconds) * time.Second
}
