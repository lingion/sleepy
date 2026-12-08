package main

import (
	"io"
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/chromedp/chromedp"
)

func TestEvalAsyncAwaitsPostResponse(t *testing.T) {
	ctx := newBrowserTestContext(t)
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/schedule" {
			w.Header().Set("Content-Type", "text/html")
			return
		}
		body, err := io.ReadAll(r.Body)
		if err != nil || r.Method != http.MethodPost || string(body) != "term=2" {
			t.Errorf("unexpected schedule request: method=%s body=%q err=%v", r.Method, body, err)
		}
		w.Header().Set("Content-Type", "text/plain")
		w.WriteHeader(http.StatusAccepted)
		io.WriteString(w, "schedule")
	}))
	defer server.Close()
	if err := chromedp.Do(ctx, chromedp.Navigate(server.URL)); err != nil {
		t.Fatal(err)
	}
	got, err := evalAsync(ctx, postJS(server.URL+"/schedule", "term=2"))
	if err != nil {
		t.Fatalf("evalAsync: %v", err)
	}
	if got != `{"s":202,"ct":"text/plain","b":"schedule"}` {
		t.Fatalf("got %q", got)
	}
}
