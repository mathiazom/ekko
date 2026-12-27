package catalog

import "time"

// Build normalizes the feeds into one numbered catalog. Feeds are processed in the order
// given, so the first one wins when the same episode appears twice.
func Build(feeds []Feed) Catalog {
	episodes := []Episode{}
	for _, feed := range feeds {
		for _, item := range feed.Items {
			episodes = append(episodes, normalize(feed.Era, item))
		}
	}
	episodes = dropDuplicates(episodes)
	assignNumbers(episodes)
	return Catalog{Episodes: episodes}
}

func normalize(era Era, item RawItem) Episode {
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
