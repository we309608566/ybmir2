package storage

import (
	"path/filepath"
	"testing"
)

func TestEnsureAccountCreatesOnceWithoutOverwritingCredentials(t *testing.T) {
	db, err := Open(filepath.Join(t.TempDir(), "accounts.db"))
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()

	created, err := db.EnsureAccount("123456", "test-hash")
	if err != nil {
		t.Fatalf("first EnsureAccount: %v", err)
	}
	if !created {
		t.Fatal("first EnsureAccount did not create the account")
	}

	created, err = db.EnsureAccount("123456", "replacement-hash")
	if err != nil {
		t.Fatalf("second EnsureAccount: %v", err)
	}
	if created {
		t.Fatal("second EnsureAccount unexpectedly reported a new account")
	}

	_, gotHash, err := db.GetAccountByUsername("123456")
	if err != nil {
		t.Fatalf("GetAccountByUsername: %v", err)
	}
	if gotHash != "test-hash" {
		t.Fatalf("existing password hash was overwritten: got %q", gotHash)
	}
}

func TestEnsureTestAccountResetsOnlyReservedAccountPassword(t *testing.T) {
	db, err := Open(filepath.Join(t.TempDir(), "accounts.db"))
	if err != nil {
		t.Fatal(err)
	}
	defer db.Close()

	if _, err := db.CreateAccount("123456", "old-test-password"); err != nil {
		t.Fatal(err)
	}
	if _, err := db.CreateAccount("ordinary-user", "ordinary-password"); err != nil {
		t.Fatal(err)
	}
	if err := db.UpdateAccountInfo("123456", "old-test-password", &AccountInfo{UserName: "Keep Profile"}); err != nil {
		t.Fatal(err)
	}

	if err := db.EnsureTestAccount("123456", "123456-hash"); err != nil {
		t.Fatalf("EnsureTestAccount: %v", err)
	}
	_, gotHash, err := db.GetAccountByUsername("123456")
	if err != nil {
		t.Fatal(err)
	}
	if gotHash != "123456-hash" {
		t.Fatalf("reserved test password not reset: got %q", gotHash)
	}

	info, err := db.GetAccountInfo("123456")
	if err != nil {
		t.Fatal(err)
	}
	if info.UserName != "Keep Profile" {
		t.Fatalf("test account profile was changed: %+v", info)
	}

	_, ordinaryHash, err := db.GetAccountByUsername("ordinary-user")
	if err != nil {
		t.Fatal(err)
	}
	if ordinaryHash != "ordinary-password" {
		t.Fatalf("ordinary account password changed: got %q", ordinaryHash)
	}

	// Repeated startup must be deterministic.
	if err := db.EnsureTestAccount("123456", "123456-hash"); err != nil {
		t.Fatalf("second EnsureTestAccount: %v", err)
	}
	_, gotHash, err = db.GetAccountByUsername("123456")
	if err != nil || gotHash != "123456-hash" {
		t.Fatalf("repeated seed mismatch: hash=%q err=%v", gotHash, err)
	}
}
