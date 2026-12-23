package sessionstate

import (
	"testing"
	"time"
)

func TestLoginAndPasswordChangeUseSharedFailuresWithDifferentLockWindows(t *testing.T) {
	store := New()
	now := time.Unix(1200, 0)

	store.RecordLoginFailure("account", 2, now)
	store.RecordPasswordChangeFailure("account", 2, now.Add(time.Second))

	if !store.LoginAccountLocked("account", 2, 60, now.Add(2*time.Second)) {
		t.Fatal("login must use configured 60-second lockout")
	}
	if !store.PasswordChangeAccountLocked("account", 2, now.Add(2*time.Second)) {
		t.Fatal("password change must see the shared failure count")
	}

	lockStart := now.Add(time.Second)
	if store.LoginAccountLocked("account", 2, 60, lockStart.Add(60*time.Second)) {
		t.Fatal("login lockout must expire at configured 60-second boundary")
	}
	if !store.PasswordChangeAccountLocked("account", 2, lockStart.Add(60*time.Second)) {
		t.Fatal("password change must retain its fixed 180-second lockout")
	}
	if !store.PasswordChangeAccountLocked("account", 2, lockStart.Add(179*time.Second)) {
		t.Fatal("password change must remain locked before 180 seconds")
	}
	if store.PasswordChangeAccountLocked("account", 2, lockStart.Add(180*time.Second)) {
		t.Fatal("password change lockout must expire at 180-second boundary")
	}
}

func TestSuccessfulAuthFlowsClearSharedFailureState(t *testing.T) {
	store := New()
	now := time.Unix(1300, 0)
	store.RecordLoginFailure("account", 1, now)

	store.CompletePasswordChange("account")
	if store.LoginAccountLocked("account", 1, 60, now.Add(time.Second)) {
		t.Fatal("successful password change must clear login failures")
	}

	store.RecordPasswordChangeFailure("account", 1, now.Add(2*time.Second))
	store.CompleteLogin("account")
	if store.PasswordChangeAccountLocked("account", 1, now.Add(3*time.Second)) {
		t.Fatal("successful login must clear password-change failures")
	}
}
