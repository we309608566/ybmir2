package client

import (
	"container/list"
	"fmt"
	"image"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/guozi9999/marfago/wil"
	"github.com/we309608566/ybmir2/internal/gameassets"
)

// HumanActorLibraries are the common Delphi appearance libraries. Their
// ownership stays with the resource loader; HumanActorRenderer never closes them.
type HumanActorLibraries struct {
	Body   *wil.File
	Hair   *wil.File
	Weapon *wil.File
}

// HumanActorAppearance is the source-derived appearance and current action frame.
type HumanActorAppearance struct {
	Dress      int
	Sex        int
	Hair       int
	Weapon     int
	Frame      int
	HitEffectNumber int
	HitEffectFrame int
	HideWeapon bool
}

// PreparedHumanActor contains CPU-side decoded WIL frames. Prepare it away from
// Update/Draw; only DrawHumanActor creates GPU textures.
type PreparedHumanActor struct {
	Body   *gameassets.HumanActorFrame
	Hair   *gameassets.HumanActorFrame
	Weapon *gameassets.HumanActorFrame
	HitEffect *gameassets.HumanActorFrame
	HitEffectError string
	WeaponOrder int
	ShowWeapon bool
	HideWeapon bool
}

const humanActorTextureCacheLimit = 128

type humanActorTextureEntry struct {
	key *image.RGBA
	texture *ebiten.Image
}

type HumanActorRenderer struct {
	textures map[*image.RGBA]*list.Element
	lru *list.List
}

func NewHumanActorRenderer() *HumanActorRenderer {
	return &HumanActorRenderer{textures: make(map[*image.RGBA]*list.Element), lru: list.New()}
}

// PrepareHumanActor resolves and decodes one appearance frame. It performs WIL
// IO/decode and therefore must run on a worker goroutine, never in the game tick.
func PrepareHumanActor(assets *gameassets.HumanActorAssets, libraries HumanActorLibraries, appearance HumanActorAppearance) (*PreparedHumanActor, error) {
	if assets == nil {
		return nil, fmt.Errorf("human actor: dynamic asset manager is nil")
	}
	if appearance.Frame < 0 || appearance.Frame >= DelphiHumanFrameCount {
		return nil, fmt.Errorf("human actor: frame %d outside 0..599", appearance.Frame)
	}
	if appearance.Sex < 0 || appearance.Sex > 1 {
		return nil, fmt.Errorf("human actor: sex %d outside 0..1", appearance.Sex)
	}
	weaponOrder, ok := DelphiHumanWeaponOrder(appearance.Sex, appearance.Frame)
	if !ok {
		return nil, fmt.Errorf("human actor: WORDER unavailable for sex %d frame %d", appearance.Sex, appearance.Frame)
	}
	bodyRef := DelphiBodyAssetFrame(appearance.Dress, appearance.Sex, appearance.Frame)
	body, bodyErr := assets.Frame(gameassets.HumanActorBodyLibrary, bodyRef.DynamicLibrary, bodyRef.LibraryIndex, bodyRef.FrameIndex, libraries.Body)
	if bodyErr != nil && (appearance.Dress != 0 || bodyRef.DynamicLibrary) {
		baseRef := DelphiBodyAssetFrame(0, appearance.Sex, appearance.Frame)
		body, bodyErr = assets.Frame(gameassets.HumanActorBodyLibrary, false, 0, baseRef.FrameIndex, libraries.Body)
	}
	if bodyErr != nil {
		return nil, fmt.Errorf("human actor body: %w", bodyErr)
	}

	var hair *gameassets.HumanActorFrame
	hairImageCount := assets.CommonImageCount(gameassets.HumanActorHairLibrary)
	if libraries.Hair != nil {
		hairImageCount = libraries.Hair.Count
	}
	if hairImageCount > 0 {
		hairRef, hasHair := DelphiHairAssetFrame(appearance.Hair, appearance.Sex, appearance.Frame, hairImageCount)
		if hasHair {
			// Actor.pas skips the hair layer when GetCachedImage returns nil.
			hair, _ = assets.Frame(gameassets.HumanActorHairLibrary, false, 0, hairRef.FrameIndex, libraries.Hair)
		}
	}

	// Actor.pas always requests a weapon frame and falls back to weapon 0
	// when the selected weapon frame is absent, including feature values 0/1.
	weaponRef := DelphiWeaponAssetFrame(appearance.Weapon, appearance.Sex, appearance.Frame)
	weapon, weaponErr := assets.Frame(gameassets.HumanActorWeaponLibrary, weaponRef.DynamicLibrary, weaponRef.LibraryIndex, weaponRef.FrameIndex, libraries.Weapon)
	if weaponErr != nil {
		baseRef := DelphiWeaponAssetFrame(0, appearance.Sex, appearance.Frame)
		weapon, weaponErr = assets.Frame(gameassets.HumanActorWeaponLibrary, false, 0, baseRef.FrameIndex, libraries.Weapon)
	}
	if weaponErr != nil {
		return nil, fmt.Errorf("human actor weapon: %w", weaponErr)
	}
	prepared := &PreparedHumanActor{Body: body, Hair: hair, Weapon: weapon, WeaponOrder: weaponOrder, ShowWeapon: DelphiHumanWeaponVisible(appearance.Weapon, false), HideWeapon: appearance.HideWeapon}
	if appearance.HitEffectNumber > 0 {
		effect, effectErr := assets.HitEffectFrame(appearance.HitEffectFrame)
		if effectErr != nil {
			prepared.HitEffectError = effectErr.Error()
		} else {
			prepared.HitEffect = effect
		}
	}
	return prepared, nil
}

// PrepareHumanActorFromAssets opens the Delphi common libraries on demand
// and prepares one actor frame. It performs file IO/WIL decode and must run
// on a worker goroutine.
func PrepareHumanActorFromAssets(assets *gameassets.HumanActorAssets, appearance HumanActorAppearance) (*PreparedHumanActor, error) {
	if assets == nil {
		return nil, fmt.Errorf("human actor: asset manager is nil")
	}
	if err := assets.LoadCommonLibraries(); err != nil {
		return nil, err
	}
	// Passing nil common-library handles makes HumanActorAssets resolve each
	// common file while holding its own lifecycle lock.
	return PrepareHumanActor(assets, HumanActorLibraries{}, appearance)
}

// DrawHumanActor composites the prepared parts using each WIL frame's own
// hotspot. Call only from Ebitengine Draw; no disk IO or WIL decode occurs here.
func (r *HumanActorRenderer) DrawHumanActor(dst *ebiten.Image, actor *PreparedHumanActor, x, y, shiftX, shiftY int) error {
	if r == nil || actor == nil {
		return fmt.Errorf("human actor renderer: renderer or actor is nil")
	}
	if actor.WeaponOrder != 0 && actor.WeaponOrder != 1 {
		return fmt.Errorf("human actor renderer: unsupported WORDER value %d", actor.WeaponOrder)
	}
	if dst == nil {
		return fmt.Errorf("human actor renderer: destination is nil")
	}
	if r.textures == nil {
		r.textures = make(map[*image.RGBA]*list.Element)
	}
	if r.lru == nil {
		r.lru = list.New()
	}

	hasWeapon := actor.Weapon != nil && actor.ShowWeapon && !actor.HideWeapon
	if hasWeapon && actor.WeaponOrder == 0 {
		if err := r.drawFrame(dst, actor.Weapon, x, y, shiftX, shiftY, false); err != nil { return err }
	}
	if err := r.drawFrame(dst, actor.Body, x, y, shiftX, shiftY, false); err != nil { return err }
	if err := r.drawFrame(dst, actor.Hair, x, y, shiftX, shiftY, false); err != nil { return err }
	if hasWeapon && actor.WeaponOrder == 1 {
		if err := r.drawFrame(dst, actor.Weapon, x, y, shiftX, shiftY, false); err != nil { return err }
	}
	// Delphi THumActor.DrawBody composites the hit-effect layer after the
	// body, hair, and weapon layers using the effect frame's own hotspot.
	if err := r.drawFrame(dst, actor.HitEffect, x, y, shiftX, shiftY, true); err != nil { return err }
	return nil
}

// DrawHumanActorIndexed mirrors the same body/hair/weapon order into the
// palette-index scene surface so later Delphi DrawBlend calls see the exact
// destination indices rather than an RGBA approximation.
func (r *HumanActorRenderer) DrawHumanActorIndexed(surface *gameassets.IndexedSurface, actor *PreparedHumanActor, x, y, shiftX, shiftY int) bool {
	if surface == nil || actor == nil { return false }
	draw := func(frame *gameassets.HumanActorFrame, antiBlend bool) bool {
		if frame == nil { return true }
		if frame.Image == nil || len(frame.Image.Indices) != frame.Image.Width*frame.Image.Height { return false }
		source := &gameassets.SceneFrame{
			Width: frame.Image.Width, Height: frame.Image.Height,
			HotX: frame.HotX, HotY: frame.HotY,
			Palette: frame.Palette, Indices: frame.Image.Indices,
		}
		px, py := DelphiHumanPartOrigin(x, y, int(frame.HotX), int(frame.HotY), shiftX, shiftY)
		if antiBlend {
			return surface.DrawAntiBlendFrame(source, px, py)
		}
		return surface.DrawFrame(source, px, py)
	}
	hasWeapon := actor.Weapon != nil && actor.ShowWeapon && !actor.HideWeapon
	if hasWeapon && actor.WeaponOrder == 0 && !draw(actor.Weapon, false) { return false }
	if !draw(actor.Body, false) || !draw(actor.Hair, false) { return false }
	if hasWeapon && actor.WeaponOrder == 1 && !draw(actor.Weapon, false) { return false }
	if !draw(actor.HitEffect, true) { return false }
	return true
}

func (r *HumanActorRenderer) drawFrame(dst *ebiten.Image, frame *gameassets.HumanActorFrame, x, y, shiftX, shiftY int, antiBlend bool) error {
	if frame == nil || frame.Image == nil || frame.Image.RGBA == nil {
		return nil
	}
	pixels := frame.Image.RGBA
	var texture *ebiten.Image
	if element := r.textures[pixels]; element != nil {
		r.lru.MoveToFront(element)
		texture = element.Value.(*humanActorTextureEntry).texture
	} else {
		texture = ebiten.NewImageFromImage(pixels)
		element := r.lru.PushFront(&humanActorTextureEntry{key: pixels, texture: texture})
		r.textures[pixels] = element
		if r.lru.Len() > humanActorTextureCacheLimit {
			oldest := r.lru.Back()
			entry := oldest.Value.(*humanActorTextureEntry)
			entry.texture.Dispose()
			delete(r.textures, entry.key)
			r.lru.Remove(oldest)
		}
	}
	px, py := DelphiHumanPartOrigin(x, y, int(frame.HotX), int(frame.HotY), shiftX, shiftY)
	var options ebiten.DrawImageOptions
	if antiBlend {
		options.Blend = delphiAntiBlend
	}
	options.GeoM.Translate(float64(px), float64(py))
	dst.DrawImage(texture, &options)
	return nil
}

// Close releases GPU textures. CPU WIL files remain owned by HumanActorAssets
// and the common resource loader.
func (r *HumanActorRenderer) Close() {
	if r == nil { return }
	for key, element := range r.textures {
		entry := element.Value.(*humanActorTextureEntry)
		entry.texture.Dispose()
		delete(r.textures, key)
	}
	if r.lru != nil {
		r.lru.Init()
	}
}
