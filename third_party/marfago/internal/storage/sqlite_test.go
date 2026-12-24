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
