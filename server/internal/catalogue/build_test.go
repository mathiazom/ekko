package catalogue

import (
	"encoding/json"
	"os"
	"reflect"
	"slices"
	"testing"
	"time"
)

func TestDropDuplicatesKeepsTheFirstOfEach(t *testing.T) {
	in := []Episode{
		{ID: "rr:a", Description: "first"},
		{ID: "rr:b"},
		{ID: "rr:a", Description: "second"},
		{ID: "papaya:c"},
	}
	got := dropDuplicates(in)
	var ids []string
	for _, e := range got {
		ids = append(ids, e.ID)
	}
	if want := []string{"rr:a", "rr:b", "papaya:c"}; !slices.Equal(ids, want) {
		t.Fatalf("ids = %v, want %v", ids, want)
	}
	if got[0].Description != "first" {
		t.Errorf("kept %q, want the first occurrence", got[0].Description)
	}
}

func TestAssignNumbers(t *testing.T) {
	at := func(hour int) time.Time { return time.Date(2020, 1, 1, hour, 0, 0, 0, time.UTC) }
	episodes := []Episode{
		{ID: "late", AirDate: "2020-03-02", published: at(9)},
		{ID: "tie-first", AirDate: "2020-01-05", published: at(9)},
		{ID: "tie-second", AirDate: "2020-01-05", published: at(9)},
		{ID: "same-day-published-later", AirDate: "2020-01-05", published: at(10)},
		{ID: "same-day-published-first", AirDate: "2020-01-05", published: at(8)},
		{ID: "early", AirDate: "2019-12-31", published: at(9)},
	}
	assignNumbers(episodes)

	wantOrder := []string{
		"early", "same-day-published-first", "tie-first", "tie-second",
		"same-day-published-later", "late",
	}
	for i, want := range wantOrder {
		if episodes[i].ID != want || episodes[i].Number != i+1 {
			t.Errorf("position %d: got %s #%d, want %s #%d", i, episodes[i].ID, episodes[i].Number, want, i+1)
		}
	}
}

func loadFixtureFeed(t *testing.T, era Era, path string) Feed {
	t.Helper()
	file, err := os.Open(path)
	if err != nil {
		t.Fatal(err)
	}
	defer file.Close()
	items, err := ParseFeed(file)
	if err != nil {
		t.Fatal(err)
	}
	return Feed{Era: era, Items: items}
}

// The example file is the contract by example; the app's tests parse the same file.
func TestBuildProducesTheExampleCatalogue(t *testing.T) {
	feeds := []Feed{
		loadFixtureFeed(t, EraRR, "../../testdata/rr-sample.rss"),
		loadFixtureFeed(t, EraPapaya, "../../testdata/papaya-sample.xml"),
	}
	built, err := json.Marshal(Build(feeds))
	if err != nil {
		t.Fatal(err)
	}
	example, err := os.ReadFile("../../testdata/catalogue.example.json")
	if err != nil {
		t.Fatal(err)
	}

	var got, want any
	if err := json.Unmarshal(built, &got); err != nil {
		t.Fatal(err)
	}
	if err := json.Unmarshal(example, &want); err != nil {
		t.Fatal(err)
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("built catalogue differs from testdata/catalogue.example.json:\n%s", built)
	}
}
