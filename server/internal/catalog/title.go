package catalog

import (
	"regexp"
	"slices"
	"strconv"
	"strings"
	"time"
	_ "time/tzdata" // the container image has no zoneinfo
)

// What the feeds put in an item's title: a date in one of several formats, a show name and
// sometimes a short extra. The tests list the real titles each rule has to cope with.

var oslo = mustLoadLocation("Europe/Oslo")

func mustLoadLocation(name string) *time.Location {
	location, err := time.LoadLocation(name)
	if err != nil {
		panic(err)
	}
	return location
}

// titleDatePattern is the date format both feeds use: 17.12.2020 or 22.12.26. The "date" group is
// the date itself, without the boundary characters.
var titleDatePattern = regexp.MustCompile(`\b(?P<date>(?P<day>\d{1,2})\.(?P<month>\d{2})\.(?P<year>\d{4}|\d{2}))\b`)

// maxTitleDateOffset is how far a title date may be from the publication day before the title
// is assumed to be a typo. In the saved feeds, genuine gaps are at most 8 days and the typos
// start at 31 days (wrong month, year or day and month swapped).
const maxTitleDateOffset = 14 * 24 * time.Hour

// airDate is the day the episode aired, which is not always the day it was published: it is
// the date in the title, unless that is missing, impossible or more than maxTitleDateOffset from
// the publication day. Then it is the publication day in Oslo.
// The result is midnight in Oslo; the time of day is meaningless.
func airDate(title string, published time.Time) time.Time {
	year, month, day := published.In(oslo).Date()
	publishedDay := time.Date(year, month, day, 0, 0, 0, 0, oslo)
	if date, ok := titleDate(title); ok && date.Sub(publishedDay).Abs() <= maxTitleDateOffset {
		return date
	}
	return publishedDay
}

// titleDate reads the date in the title. ok is false if there is none or it does not exist.
func titleDate(title string) (time.Time, bool) {
	match := titleDatePattern.FindStringSubmatch(title)
	if match == nil {
		return time.Time{}, false
	}
	// The groups hold only digits, so Atoi cannot fail.
	year, _ := strconv.Atoi(match[titleDatePattern.SubexpIndex("year")])
	month, _ := strconv.Atoi(match[titleDatePattern.SubexpIndex("month")])
	day, _ := strconv.Atoi(match[titleDatePattern.SubexpIndex("day")])
	if year < 100 {
		year += 2000
	}
	date := time.Date(year, time.Month(month), day, 0, 0, 0, 0, oslo)
	// time.Date rolls an impossible date over (31 February becomes 3 March), so compare.
	return date, date.Year() == year && int(date.Month()) == month && date.Day() == day
}

// extra is the short extra for specials ("live fra Hove"), or "" for an ordinary episode.
// Ordinary episodes are titled with the date and the show's name, and that is not an extra.
func extra(title string) string {
	words := strings.Fields(removeDate(title))
	for len(words) > 0 && isNoise(words[0]) {
		words = words[1:]
	}
	// "SESONGSTART - Papaya": the show name after a dash is a label. Without a dash it stays,
	// as in "Best of Papaya".
	if n := len(words); n >= 2 && strings.EqualFold(words[n-1], "papaya") && isNoise(words[n-2]) {
		words = words[:n-2]
	}
	return strings.Trim(strings.Join(words, " "), separators)
}

// separators is the punctuation that sits between the date, the show name and the extra.
const separators = " .,:;-–"

// The show name is noise only at the start of a title ("Radioresepsjonen live fra Hove"). Further
// in it is part of the extra ("Best of Papaya").
var leadingNoise = []string{"radioresepsjonen", "papaya"}

// isNoise reports whether word is only punctuation, or one of the noise words, ignoring case.
func isNoise(word string) bool {
	word = strings.ToLower(strings.Trim(word, separators))
	return word == "" || slices.Contains(leadingNoise, word)
}

// removeDate cuts the first date out of the title, whether or not it is a valid one.
func removeDate(title string) string {
	match := titleDatePattern.FindStringSubmatchIndex(title)
	if match == nil {
		return title
	}
	start := 2 * titleDatePattern.SubexpIndex("date")
	return title[:match[start]] + " " + title[match[start+1]:]
}

// recapPhrases are what the feeds call a recap in its title: Papaya the first, RR the second.
var recapPhrases = []string{"best of", "det beste fra"}

// isCompilation reports whether the episode is a recap of episodes that already came out, which
// the app hides. See docs/server.md#compilation-episodes-are-flagged-not-dropped.
func isCompilation(title string, published time.Time) bool {
	lowerTitle := strings.ToLower(title)
	isNamedInTitle := func(phrase string) bool { return strings.Contains(lowerTitle, phrase) }
	if slices.ContainsFunc(recapPhrases, isNamedInTitle) {
		return true
	}
	_, hasDate := titleDate(title)
	if hasDate {
		return false
	}
	if published.In(oslo).Weekday() != time.Friday {
		return false
	}
	return true
}
