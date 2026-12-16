package updates

import (
	"errors"
	"io"
	"net/http"
	"net/url"
	"time"
)

const Source = "https://github.com/joshua-builds-stuff/snowfall/releases/"

func allowed(u *url.URL) bool {
	return u.Scheme == "https" && u.User == nil && (u.Host == "github.com" || u.Host == "release-assets.githubusercontent.com" || u.Host == "objects.githubusercontent.com")
}
func redirect(req *http.Request, via []*http.Request) error {
	if len(via) > 4 || !allowed(req.URL) {
		return errors.New("unsafe redirect")
	}
	return nil
}
func Fetch(address string, limit int64) ([]byte, error) {
	req, err := http.NewRequest(http.MethodGet, address, nil)
	if err != nil || !allowed(req.URL) {
		return nil, errors.New("invalid download source")
	}
	req.Header.Set("Accept-Encoding", "identity")
	c := http.Client{Timeout: 2 * time.Minute, CheckRedirect: redirect}
	res, err := c.Do(req)
	if err != nil {
		return nil, err
	}
	defer res.Body.Close()
	if res.StatusCode != 200 || res.ContentLength > limit {
		return nil, errors.New("release unavailable")
	}
	return bounded(res.Body, limit)
}
func bounded(r io.Reader, limit int64) ([]byte, error) {
	data, err := io.ReadAll(io.LimitReader(r, limit+1))
	if err != nil || int64(len(data)) > limit {
		return nil, errors.New("invalid or oversized data")
	}
	return data, nil
}
