package client

import "testing"

func TestCharacterInfoTextAnchorsMatchPinnedDelphiScene(t *testing.T) {
	cases := []struct {
		slot int
		want [4]int
	}{
		{0, [4]int{117, 493, 522, 552}},
		{1, [4]int{671, 495, 524, 554}},
	}
	for _, tc := range cases {
		x, nameY, levelY, jobY := characterInfoTextAnchors(tc.slot)
		if got := [4]int{x, nameY, levelY, jobY}; got != tc.want {
			t.Errorf("slot %d text anchors = %v, want %v", tc.slot, got, tc.want)
		}
	}
}

func TestCharacterJobNamesMatchPinnedMShareDefaults(t *testing.T) {
	cases := []struct {
		job  int
		want string
	}{
		{0, "战士"},
		{1, "魔法师"},
		{2, "道士"},
		{3, "未知"},
	}
	for _, tc := range cases {
		if got := characterJobName(tc.job); got != tc.want {
			t.Errorf("job %d name = %q, want %q", tc.job, got, tc.want)
		}
	}
}
