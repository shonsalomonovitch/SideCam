package cloud

import (
	"encoding/json"
	"slices"
	"strings"
)

type listingReport struct {
	Primary     int `json:"primary"`
	Legacy      int `json:"legacy"`
	Homes       int `json:"homes"`
	HomeDevices int `json:"home_devices"`
	HomeLookup  int `json:"home_lookup"`
}

type accountRequest func(string, string) ([]byte, error)

// DiscoverCameras uses signed read-only requests. The report contains
// aggregate counts only; it never includes account, device or home IDs.
func (a *Account) DiscoverCameras() ([]*Device, listingReport, error) {
	return discoverCameras(a.request)
}

func discoverCameras(request accountRequest) ([]*Device, listingReport, error) {
	report := listingReport{Primary: -1, Legacy: -1, Homes: -1, HomeDevices: -1, HomeLookup: -1}
	devices, primaryErr := devicePages(request, nil)
	if primaryErr == nil {
		report.Primary = len(devices)
		if cameras := camerasOnly(devices); len(cameras) != 0 {
			return cameras, report, nil
		}
	}

	legacy, legacyErr := request("/home/device_list", `{"getVirtualModel":false,"getHuamiDevices":0}`)
	if legacyErr == nil {
		var list struct {
			Devices []*Device `json:"list"`
		}
		legacyErr = json.Unmarshal(legacy, &list)
		if legacyErr == nil {
			report.Legacy = len(list.Devices)
			if cameras := camerasOnly(list.Devices); len(cameras) != 0 {
				return cameras, report, nil
			}
		}
	}

	homes, homeErr := request("/v2/homeroom/gethome",
		`{"limit":150,"fetch_share":true,"fetch_share_dev":true,"plat_form":0,"app_ver":9}`)
	if homeErr == nil {
		var dids []string
		report.Homes, dids, homeErr = homeDeviceIDs(homes)
		if homeErr == nil {
			report.HomeDevices = len(dids)
			report.HomeLookup = 0
			var fromHomes []*Device
			for chunk := range slices.Chunk(dids, 150) {
				results, queryErr := devicePages(request, chunk)
				if queryErr != nil {
					continue
				}
				report.HomeLookup += len(results)
				fromHomes = append(fromHomes, results...)
			}
			if cameras := camerasOnly(fromHomes); len(cameras) != 0 {
				return cameras, report, nil
			}
		}
	}

	if primaryErr != nil && legacyErr != nil && homeErr != nil {
		return nil, report, primaryErr
	}
	return nil, report, nil
}

func devicePages(request accountRequest, dids []string) ([]*Device, error) {
	args := map[string]any{"limit": 200, "get_split_device": true, "get_third_device": true}
	if len(dids) != 0 {
		args["dids"] = dids
	}
	var all []*Device
	for range 12 {
		encoded, err := json.Marshal(args)
		if err != nil {
			return all, err
		}
		data, err := request("/v2/home/device_list_page", string(encoded))
		if err != nil {
			return all, err
		}
		var page struct {
			List    []*Device `json:"list"`
			HasMore bool      `json:"has_more"`
			Next    string    `json:"next_start_did"`
		}
		if err := json.Unmarshal(data, &page); err != nil {
			return all, err
		}
		all = append(all, page.List...)
		if !page.HasMore || page.Next == "" || args["start_did"] == page.Next {
			break
		}
		args["start_did"] = page.Next
	}
	return all, nil
}

func homeDeviceIDs(data []byte) (int, []string, error) {
	type room struct {
		IDs []json.RawMessage `json:"dids"`
	}
	type home struct {
		room
		Rooms []room `json:"roomlist"`
	}
	var result struct {
		Homes  []home `json:"homelist"`
		Shared []home `json:"share_home_list"`
	}
	if err := json.Unmarshal(data, &result); err != nil {
		return -1, nil, err
	}
	var ids []string
	seen := make(map[string]bool)
	for _, home := range append(result.Homes, result.Shared...) {
		for _, room := range append([]room{home.room}, home.Rooms...) {
			for _, raw := range room.IDs {
				var id string
				if json.Unmarshal(raw, &id) != nil {
					var number json.Number
					if json.Unmarshal(raw, &number) != nil {
						continue
					}
					id = string(number)
				}
				if strings.TrimSpace(id) != "" && !seen[id] {
					seen[id] = true
					ids = append(ids, id)
				}
			}
		}
	}
	return len(result.Homes) + len(result.Shared), ids, nil
}

func camerasOnly(devices []*Device) []*Device {
	cameras := make([]*Device, 0, len(devices))
	seen := make(map[string]bool)
	for _, device := range devices {
		if device == nil || device.Did == "" || !device.IsCamera() || seen[device.Did] {
			continue
		}
		if device.IP == "" || device.IP == "0.0.0.0" {
			device.IP = device.LocalIP
		}
		seen[device.Did] = true
		cameras = append(cameras, device)
	}
	return cameras
}
