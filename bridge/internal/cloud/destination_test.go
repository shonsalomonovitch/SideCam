package cloud

import (
	"net/url"
	"testing"
)

func TestOnlyXiaomiHTTPSDestinationsAreTrusted(t *testing.T) {
	destinations := map[string]bool{
		"https://account.xiaomi.com/pass/serviceLogin":  true,
		"https://sts.api.io.mi.com/":                    true,
		"https://sg.api.io.mi.com/app/home/device_list": true,
		"http://account.xiaomi.com/pass/serviceLogin":   false,
		"https://account.xiaomi.com.invalid/":           false,
		"https://xiaomi.com@invalid.example/":           false,
		"https://account.xiaomi.com:8443/":              false,
	}
	for address, want := range destinations {
		destination, err := url.Parse(address)
		if err != nil {
			t.Fatal(err)
		}
		if got := trustedDestination(destination); got != want {
			t.Errorf("destination %s was allowed=%t, want %t", address, got, want)
		}
	}
}
