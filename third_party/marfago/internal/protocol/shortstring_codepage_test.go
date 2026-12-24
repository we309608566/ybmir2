package protocol

import (
	"bytes"
	"testing"

	"golang.org/x/text/encoding/simplifiedchinese"
)

func TestUserEntryShortStringsUseDelphiCodePage936(t *testing.T) {
	var entry UserEntry
	entry.SetUserName("传奇")
	encoded, err := simplifiedchinese.GBK.NewEncoder().Bytes([]byte("传奇"))
	if err != nil {
		t.Fatal(err)
	}
	bytes := entry.Bytes()
	const userNameOffset = 11 + 11
	if int(bytes[userNameOffset]) != len(encoded) {
		t.Fatalf("short-string length = %d, want GBK byte length %d", bytes[userNameOffset], len(encoded))
	}
	if !bytes.Equal(bytes[userNameOffset+1:userNameOffset+1+len(encoded)], encoded) {
		t.Fatalf("wire bytes = %v, want GBK %v", bytes[userNameOffset+1:userNameOffset+1+len(encoded)], encoded)
	}
	if got := entry.UserName(); got != "传奇" {
		t.Fatalf("decoded user name = %q, want UTF-8 original", got)
	}
}

func TestUserEntryAddShortStringsUseDelphiCodePage936(t *testing.T) {
	var entry UserEntryAdd
	entry.SetQuiz2("问题一")
	entry.SetAnswer2("答案")
	wire := entry.Bytes()
	decoded := UserEntryAddFromBytes(wire)
	if decoded.Quiz2() != "问题一" || decoded.Answer2() != "答案" {
		t.Fatalf("GBK short-string round trip = %q/%q", decoded.Quiz2(), decoded.Answer2())
	}
	if bytes.Contains(wire, []byte("问题一")) {
		t.Fatal("UTF-8 bytes were written instead of Delphi GBK bytes")
	}
}
