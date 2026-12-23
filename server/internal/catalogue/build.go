package catalogue

import "time"

// Build normalises the feeds into one numbered catalogue. Feeds are processed in the order
// given, so the first one wins when the same episode appears twice.
func Build(feeds []Feed) Catalogue {
	episodes := []Episode{}
	for _, feed := range feeds {
		for _, item := range feed.Items {
			episodes = append(episodes, normalise(feed.Era, item))
		}
	}
	episodes = dropDuplicates(episodes)
	assignNumbers(episodes)
	return Catalogue{Episodes: episodes}
}

func normalise(era Era, item RawItem) Episode {
	compilation := isCompilation(item.Title, item.PubDate)
	// A compilation is hidden, and its title is a joke headline, not a special's label.
	special := ""
	if !compilation {
		special = extra(item.Title)
	}
	return Episode{
		ID:              string(era) + ":" + item.GUID,
		Era:             era,
		AirDate:         airDate(item.Title, item.PubDate).Format(time.DateOnly),
		Extra:           special,
		Compilation:     compilation,
		Description:     cleanDescription(item.Description),
		AudioURL:        item.EnclosureURL,
		DurationSeconds: int(item.Duration.Seconds()),
		published:       item.PubDate,
	}
}
