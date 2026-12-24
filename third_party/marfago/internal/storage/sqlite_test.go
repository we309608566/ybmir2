package storage

import (
	"database/sql"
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


func TestMigrateGuildsPreservesLegacyRows(t *testing.T) {
	path := filepath.Join(t.TempDir(), "legacy.db")
	legacy, err := sql.Open("sqlite3", path)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := legacy.Exec(`CREATE TABLE guilds (
		id INTEGER PRIMARY KEY,
		name TEXT NOT NULL UNIQUE,
		leader_id INTEGER NOT NULL,
		created_at DATETIME DEFAULT CURRENT_TIMESTAMP
	)`); err != nil {
		t.Fatal(err)
	}
	if _, err := legacy.Exec(`INSERT INTO guilds (id, name, leader_id) VALUES (7, 'LegacyGuild', 42)`); err != nil {
		t.Fatal(err)
	}
	if err := legacy.Close(); err != nil {
		t.Fatal(err)
	}

	db, err := Open(path)
	if err != nil {
		t.Fatalf("Open with legacy guild schema: %v", err)
	}
	defer db.Close()

	var id, leaderID int
	var name string
	if err := db.DB().QueryRow(`SELECT id, name, leader_id FROM guilds_legacy_backup WHERE id=7`).Scan(&id, &name, &leaderID); err != nil {
		t.Fatalf("legacy guild row was not preserved: %v", err)
	}
	if id != 7 || name != "LegacyGuild" || leaderID != 42 {
		t.Fatalf("legacy guild row changed: id=%d name=%q leader=%d", id, name, leaderID)
	}

	var masterColumn int
	rows, err := db.DB().Query(`PRAGMA table_info(guilds)`)
	if err != nil {
		t.Fatal(err)
	}
	for rows.Next() {
		var cid, notnull, pk int
		var column, dataType string
		var defaultValue sql.NullString
		if err := rows.Scan(&cid, &column, &dataType, &notnull, &defaultValue, &pk); err != nil {
			rows.Close()
			t.Fatal(err)
		}
		if column == "master" {
			masterColumn++
		}
	}
	if err := rows.Err(); err != nil {
		rows.Close()
		t.Fatal(err)
	}
	rows.Close()
	if masterColumn != 1 {
		t.Fatal("current guilds table was not created after preserving legacy table")
	}
}
