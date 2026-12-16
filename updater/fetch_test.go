package updates

import (
	"io"
	"net/http"
	"strings"
	"testing"
)

type transportFunc func(*http.Request) (*http.Response, error)

func (f transportFunc) RoundTrip(req *http.Request) (*http.Response, error) { return f(req) }

func TestDownload(t *testing.T) {
	// Exercise the production HTTP client without opening a network connection.
	previous := http.DefaultTransport
	t.Cleanup(func() { http.DefaultTransport = previous })
	for _, tc := range []struct {
		name, redirect string
		status         int
		length         int64
		ok             bool
	}{
		{"asset", "https://release-assets.githubusercontent.com/object", 200, 4, true},
		{"missing", "", 404, 4, false},
		{"declared-too-big", "", 200, 5, false},
		{"redirect-offsite", "https://example.org/asset", 200, 4, false},
		{"insecure", "http://github.com/asset", 200, 4, false},
	} {
		t.Run(tc.name, func(t *testing.T) {
			calls := 0
			http.DefaultTransport = transportFunc(func(r *http.Request) (*http.Response, error) {
				calls++
				if !allowed(r.URL) || r.Method != "GET" || r.Header.Get("Accept-Encoding") != "identity" {
					t.Fatal("invalid HTTP request")
				}
				res := &http.Response{Request: r, StatusCode: tc.status, Header: make(http.Header), Body: io.NopCloser(strings.NewReader("data")), ContentLength: tc.length}
				if calls == 1 && tc.redirect != "" {
					res.StatusCode = 302
					res.Header.Set("Location", tc.redirect)
				}
				return res, nil
			})
			b, err := Fetch(Source+"latest/download/"+ManifestName, 4)
			if (err == nil) != tc.ok || (tc.ok && (calls != 2 || string(b) != "data")) {
				t.Fatalf("unexpected result %q %v", b, err)
			}
		})
	}
}
