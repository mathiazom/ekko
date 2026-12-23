package catalogue

import (
	"cmp"
	"slices"
	"strings"
)

// The rules below turn what the feeds publish into the contract; the title rules are in title.go.

// cleanDescription makes a feed description fit for display.
func cleanDescription(raw string) string {
	lines := strings.Split(raw, "\n")
	cleaned := make([]string, 0, len(lines))
	for _, line := range lines {
		// Fields drops all surrounding whitespace, including the \r of a \r\n line break.
		line = strings.Join(strings.Fields(line), " ")
		if line == "" && (len(cleaned) == 0 || cleaned[len(cleaned)-1] == "") {
			continue // no leading blank line, and never two in a row
		}
		cleaned = append(cleaned, line)
	}
	text := strings.TrimSpace(strings.Join(cleaned, "\n"))
	if text == "." {
		return "" // some episodes use a lone dot as "no description"
	}
	return text
}

// dropDuplicates removes episodes whose ID has already been seen. The feeds do contain the same
// audio file twice. Keep the first one and preserve order.
func dropDuplicates(episodes []Episode) []Episode {
	seen := make(map[string]struct{}, len(episodes))
	unique := make([]Episode, 0, len(episodes))
	for _, episode := range episodes {
		if _, duplicate := seen[episode.ID]; duplicate {
			continue
		}
		seen[episode.ID] = struct{}{}
		unique = append(unique, episode)
	}
	return unique
}

// assignNumbers sorts the episodes into one timeline and numbers them from 1: oldest air date
// first, then earliest publication. Episodes that tie on both keep their input order.
// The number is display-only, see docs/product.md#no-titles-shown-the-running-number-is-display-only.
func assignNumbers(episodes []Episode) {
	slices.SortStableFunc(episodes, func(a, b Episode) int {
		return cmp.Or(
			cmp.Compare(a.AirDate, b.AirDate),
			a.published.Compare(b.published),
		)
	})
	for i := range episodes {
		episodes[i].Number = i + 1
	}
}
