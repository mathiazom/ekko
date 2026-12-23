package catalogue

import "time"

type Era string

const (
	EraRR     Era = "rr"
	EraPapaya Era = "papaya"
)

// Catalogue is the JSON contract. The example in testdata/catalogue.example.json is
// the contract by example; the app parses the same file in its tests.
type Catalogue struct {
	Episodes []Episode `json:"episodes"`
}

type Episode struct {
	ID     string `json:"id"`
	Era    Era    `json:"era"`
	Number int    `json:"number"`
	// AirDate is yyyy-mm-dd (time.DateOnly): a calendar day, not a moment.
	AirDate         string `json:"airDate"`
	Extra           string `json:"extra,omitempty"`
	Compilation     bool   `json:"compilation,omitempty"`
	Description     string `json:"description"`
	AudioURL        string `json:"audioUrl"`
	DurationSeconds int    `json:"durationSeconds"`

	// published breaks ties between episodes with the same air date. Not part of the contract.
	published time.Time
}
