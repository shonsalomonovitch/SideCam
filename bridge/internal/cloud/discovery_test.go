package cloud

import (
	"errors"
	"reflect"
	"strings"
	"testing"
)

func TestDiscoveryFollowsAuthorizedHomeDevices(t *testing.T) {
	request := func(endpoint, body string) ([]byte, error) {
		switch endpoint {
		case "/home/device_list":
			return []byte(`{"list":[]}`), nil
		case "/v2/homeroom/gethome":
			return []byte(`{"homelist":[{"dids":["camera"],"roomlist":[{"dids":["camera",123]}]}]}`), nil
		case "/v2/home/device_list_page":
			if !strings.Contains(body, "\"dids\"") {
				return []byte(`{"list":[]}`), nil
			}
			if !strings.Contains(body, `"dids":["camera","123"]`) {
				t.Fatalf("unexpected IDs: %s", body)
			}
			return []byte(`{"list":[{"did":"camera","model":"chuangmi.camera.029a02",
                "local_ip":"192.0.2.2","isOnline":true},{"did":"123","model":"example.light.lamp"}]}`), nil
		}
		return nil, errors.New("unexpected request")
	}
	cameras, report, err := discoverCameras(request)
	if err != nil || len(cameras) != 1 || cameras[0].IP != "192.0.2.2" ||
		cameras[0].Online == nil || !*cameras[0].Online {
		t.Fatalf("unexpected result: count=%d report=%+v err=%v", len(cameras), report, err)
	}
	if report.HomeDevices != 2 || report.HomeLookup != 2 {
		t.Fatalf("unexpected aggregate report: %+v", report)
	}
}

func TestDeviceListPaginationAndDeduplication(t *testing.T) {
	page := 0
	request := func(endpoint, body string) ([]byte, error) {
		page++
		if page == 1 {
			return []byte(`{"list":[{"did":"one","model":"example.camera.one"}],"has_more":true,"next_start_did":"next"}`), nil
		}
		if !strings.Contains(body, `"start_did":"next"`) {
			t.Fatalf("missing cursor: %s", body)
		}
		return []byte(`{"list":[{"did":"one","model":"example.camera.one"},
            {"did":"two","spec_type":"urn:miot-spec-v2:device:camera:example"}]}`), nil
	}
	cameras, _, err := discoverCameras(request)
	if err != nil || len(cameras) != 2 {
		t.Fatalf("unexpected result: count=%d err=%v", len(cameras), err)
	}
	if got := []string{cameras[0].Did, cameras[1].Did}; !reflect.DeepEqual(got, []string{"one", "two"}) {
		t.Fatalf("unexpected camera set: %v", got)
	}
}
