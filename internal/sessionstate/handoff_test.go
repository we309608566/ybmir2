package sessionstate

import "testing"

func TestHandoffRequiresMatchingAccountAndCertification(t *testing.T) {
	store := New()
	store.PutHandoff(Handoff{
		AccountName: "hero",
		AccountID: 42,
		Certification: 123456,
		RemoteIP: "127.0.0.1",
	})

	if h, ok := store.GetHandoff(123456, "HERO", "127.0.0.1"); !ok || h.AccountID != 42 {
		t.Fatalf("valid Delphi handoff not found: %+v, %v", h, ok)
	}
	if _, ok := store.GetHandoff(123456, "other", "127.0.0.1"); ok {
		t.Fatal("handoff accepted a different account")
	}
	// TFrmIDSoc.GetAdmission receives the IP but its IP equality check is
	// commented out in the pinned Delphi source; changing networks is allowed.
	if h, ok := store.GetHandoff(123456, "hero", "127.0.0.2"); !ok || h.AccountID != 42 {
		t.Fatalf("Delphi-compatible handoff rejected a changed remote IP: %+v, %v", h, ok)
	}
	if _, ok := store.GetHandoff(123457, "hero", "127.0.0.1"); ok {
		t.Fatal("handoff accepted a different certification")
	}
}

func TestHandoffsAreRuntimeScopedAndRevocable(t *testing.T) {
	first, second := New(), New()
	h := Handoff{AccountName: "hero", AccountID: 42, Certification: 99, RemoteIP: "127.0.0.1"}
	first.PutHandoff(h)

	if _, ok := second.GetHandoff(99, "hero", "127.0.0.1"); ok {
		t.Fatal("handoff leaked into another runtime")
	}
	first.DeleteHandoff(99)
	if _, ok := first.GetHandoff(99, "hero", "127.0.0.1"); ok {
		t.Fatal("revoked handoff remained available")
	}
}
