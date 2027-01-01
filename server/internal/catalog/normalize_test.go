package catalog

import (
	"testing"
	"time"
)

func mustPubDate(t *testing.T, s string) time.Time {
	t.Helper()
	published, err := parsePubDate(s)
	if err != nil {
		t.Fatal(err)
	}
	return published
}

// Titles are taken from the real feeds; the dates in pubDate are made up where it matters.
func TestAirDate(t *testing.T) {
	cases := []struct {
		name, title, pubDate, want string
	}{
		{"dd.mm.yyyy first", "17.12.2020 Radioresepsjonen", "Thu, 17 Dec 2020 13:30:00 GMT", "2020-12-17"},
		{"title date wins over pubDate", "04.12.2015  Det beste fra Radioresepsjonen uke 49.", "Mon, 07 Dec 2015 10:00:00 GMT", "2015-12-04"},
		{"single-digit day and two-digit year", "9.12.25 - Papaya", "Tue, 09 Dec 2025 13:00:00 GMT", "2025-12-09"},
		{"trailing dot after the date", "21.10.26. - Papaya", "Wed, 21 Oct 2026 13:00:00 GMT", "2026-10-21"},
		{"date after the show name", "Radioresepsjonen 24.12.15", "Thu, 24 Dec 2015 13:00:00 GMT", "2015-12-24"},
		{"title date wins when pubDate is a day off", "30.01.2015 Absolutt Radioresepsjonen 2007-2015", "Thu, 29 Jan 2015 11:00:00 GMT", "2015-01-30"},
		{"title date wins at exactly 14 days from pubDate", "01.03.2020 Radioresepsjonen", "Sun, 15 Mar 2020 12:00:00 GMT", "2020-03-01"},
		{"pubDate wins when the title date is 15 days away", "01.03.2020 Radioresepsjonen", "Mon, 16 Mar 2020 12:00:00 GMT", "2020-03-16"},
		{"pubDate wins when the title has the wrong year", "17.12.12 - Papaya", "Wed, 17 Dec 2025 13:00:00 GMT", "2025-12-17"},
		{"pubDate wins when the title has the wrong month", "03.11.14 Radioresepsjonen", "Wed, 03 Dec 2014 13:00:00 GMT", "2014-12-03"},
		{"pubDate wins when the title has day and month swapped", "10.12.2015 Radioresepsjonen ", "Mon, 12 Oct 2015 14:37:00 GMT", "2015-10-12"},
		{"invalid month falls back to pubDate", "30.14.2012 Radioresepsjonen", "Tue, 23 Oct 2012 14:00:00 GMT", "2012-10-23"},
		{"impossible date falls back to pubDate", "31.02.2012 Radioresepsjonen", "Thu, 01 Mar 2012 14:00:00 GMT", "2012-03-01"},
		{"no date at all falls back to pubDate", "Påskekoronaspesial", "Sat, 11 Apr 2020 14:00:00 GMT", "2020-04-11"},
		{"fallback uses the Oslo day, not the UTC day", "Nyttårsspesial", "Thu, 31 Dec 2026 23:30:00 GMT", "2027-01-01"},
		{"fallback in summer time", "Sommerspesial", "Mon, 15 Jun 2026 22:30:00 GMT", "2026-06-16"},
	}
	for _, c := range cases {
		t.Run(c.name, func(t *testing.T) {
			got := airDate(c.title, mustPubDate(t, c.pubDate)).Format(time.DateOnly)
			if got != c.want {
				t.Errorf("airDate(%q) = %s, want %s", c.title, got, c.want)
			}
		})
	}
}

func TestExtra(t *testing.T) {
	cases := []struct{ title, want string }{
		// Ordinary episodes: date and show name only.
		{"17.12.2020 Radioresepsjonen", ""},
		{"16.12.2020  Radioresepsjonen  ", ""},
		{"Radioresepsjonen 22.08.2016", ""},
		{"Radioresepsjonen 24.12.15", ""},
		{"22.12.26 - Papaya ", ""},
		{"21.10.26. - Papaya", ""},
		{"28.10.26", ""},
		{"30.14.2012 Radioresepsjonen", ""}, // an unreadable date is not an extra either
		// Specials: what is left is the extra.
		{"10.10.2012 Radioresepsjonen - riktig versjon", "riktig versjon"},
		{"12.06.2014 Radioresepsjonen live fra Hove", "live fra Hove"},
		{"14.08.2015 Radioresepsjonen. Øya.", "Øya"},
		{"04.12.2015  Det beste fra Radioresepsjonen uke 49.", "Det beste fra Radioresepsjonen uke 49"},
		{"12.08.26 - Best of Papaya", "Best of Papaya"},
		{"11.08.26 - Sommer i Papaya", "Sommer i Papaya"},
		{"Jeg har sluttet med den kunsten", "Jeg har sluttet med den kunsten"},
		{"Påskekoronaspesial", "Påskekoronaspesial"},
		// The show name after a dash is a label, not part of the extra.
		{"08.01.24 - SESONGPREMIERE! - Papaya", "SESONGPREMIERE!"},
		{"SESONGSTART - - Papaya", "SESONGSTART"},
	}
	for _, c := range cases {
		t.Run(c.title, func(t *testing.T) {
			if got := extra(c.title); got != c.want {
				t.Errorf("extra(%q) = %q, want %q", c.title, got, c.want)
			}
		})
	}
}

func TestCleanDescription(t *testing.T) {
	cases := []struct{ name, raw, want string }{
		{"trailing space", "Takk for mej og dej. ", "Takk for mej og dej."},
		{"empty", "", ""},
		{"placeholder dot", ".", ""},
		{"a dot is only a placeholder on its own", "Slutt.", "Slutt."},
		{"repeated spaces", "  to  mellomrom   her ", "to mellomrom her"},
		{"windows line breaks", "linje én\r\nlinje to", "linje én\nlinje to"},
		{"one blank line is kept", "avsnitt ett\n\navsnitt to", "avsnitt ett\n\navsnitt to"},
		{"multiple paragraphs with double line breaks", "a\n\nb\n\nc", "a\n\nb\n\nc"},
		{"long runs of blank lines collapse", "a\n\n\n\n\nb", "a\n\nb"},
		{"spaces at the end of lines", "a  \nb \n\n c", "a\nb\n\nc"},
		{"text that looks like markup is kept", "Vi <3 dere", "Vi <3 dere"},
	}
	for _, c := range cases {
		t.Run(c.name, func(t *testing.T) {
			if got := cleanDescription(c.raw); got != c.want {
				t.Errorf("cleanDescription(%q) = %q, want %q", c.raw, got, c.want)
			}
		})
	}
}

func TestIsCompilation(t *testing.T) {
	cases := []struct {
		name, title, pubDate string
		want                 bool
	}{
		{"undated title published on a Friday", "Hatt og frakk, men ingen jeger", "Fri, 11 Dec 2026 12:00:00 GMT", true},
		{"labeled best of", "12.08.26 - Best of Papaya", "Wed, 12 Aug 2026 12:00:00 GMT", true},
		{"best of in any case", "10.06.25 - Best Of Papaya", "Tue, 10 Jun 2025 12:00:00 GMT", true},
		{"RR recap", "04.12.2015 Radioresepsjonen - det beste fra uke 49", "Fri, 04 Dec 2015 13:00:00 GMT", true},
		{"RR recap with the show name last", "04.12.2015  Det beste fra Radioresepsjonen uke 49.", "Fri, 04 Dec 2015 13:00:00 GMT", true},
		{"best of on a Friday", "13.03.26 - Best of Papaya", "Fri, 13 Mar 2026 12:00:00 GMT", true},
		{"ordinary episode", "22.12.26 - Papaya ", "Tue, 22 Dec 2026 13:00:00 GMT", false},
		{"dated episode published on a Friday", "18.12.26 - Papaya", "Fri, 18 Dec 2026 13:00:00 GMT", false},
		{"undated title on another weekday is a bonus episode", "Podkasten Papaya er rellion", "Wed, 16 Oct 2024 12:00:00 GMT", false},
		{"Friday is judged in Oslo time", "Fotball er livets grøt", "Thu, 18 Jun 2026 22:30:00 GMT", true},
		{"a special with a date", "06.09.2021 - Verdenspremiere på Papaya!", "Mon, 06 Sep 2021 12:00:00 GMT", false},
		{"RR episode", "17.12.2020 Radioresepsjonen", "Thu, 17 Dec 2020 13:30:00 GMT", false},
	}
	for _, c := range cases {
		t.Run(c.name, func(t *testing.T) {
			if got := isCompilation(c.title, mustPubDate(t, c.pubDate)); got != c.want {
				t.Errorf("isCompilation(%q) = %v, want %v", c.title, got, c.want)
			}
		})
	}
}

func TestNormalizeLeavesNoExtraOnACompilation(t *testing.T) {
	item := RawItem{
		GUID:         "9003",
		Title:        "12.08.26 - Best of Papaya",
		PubDate:      mustPubDate(t, "Wed, 12 Aug 2026 12:00:00 GMT"),
		EnclosureURL: "https://audio.example.test/a.mp3",
	}
	got := normalize(EraPapaya, item)
	if !got.Compilation || got.Extra != "" {
		t.Errorf("Compilation = %v, Extra = %q; want true and no extra", got.Compilation, got.Extra)
	}
}
