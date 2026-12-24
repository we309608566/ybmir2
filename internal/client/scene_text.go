package client

import (
	"bytes"
	"fmt"
	"image/color"
	"os"
	"strconv"
	"sync"

	"github.com/hajimehoshi/ebiten/v2"
	"github.com/hajimehoshi/ebiten/v2/text/v2"
	"github.com/we309608566/ybmir2/internal/loginui"
)

// Delphi's default Canvas font is 9pt (MShare.pas:216-228). At 96 DPI this
// maps to 12 logical pixels. Android does not ship SimSun, so the renderer
// prefers an installed CJK serif face and records that fallback explicitly.
const (
	delphiDefaultFontPixels = 12.0 // 9pt * 96 / 72
	delphiButtonFontPixels  = 16.0 // 12pt * 96 / 72
)

var regularSceneFontPaths = []string{
	"/system/fonts/NotoSerifCJK-Regular.ttc",
	"/system/fonts/NotoSansCJK-Regular.ttc",
	"/system/fonts/DroidSansFallback.ttf",
	"/usr/share/fonts/opentype/noto/NotoSerifCJK-Regular.ttc",
	"/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
	"/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc",
	"/usr/share/fonts/truetype/wqy/wqy-zenhei.ttf",
}

var boldSceneFontPaths = []string{
	"/system/fonts/NotoSerifCJK-Bold.ttc",
	"/system/fonts/NotoSansCJK-Bold.ttc",
	"/usr/share/fonts/opentype/noto/NotoSerifCJK-Bold.ttc",
	"/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
}

type sceneTextRenderer struct {
	normalFace    *text.GoTextFace
	buttonFace    *text.GoTextFace
	syntheticBold bool
	fontPath      string
	fontError     error
	options       text.DrawOptions
}

var (
	sceneFontOnce       sync.Once
	sceneRegularSource  *text.GoTextFaceSource
	sceneBoldSource     *text.GoTextFaceSource
	sceneFontPath       string
	sceneFontLoadError  error
	sceneSyntheticBold  bool
)

func newSceneTextRenderer() *sceneTextRenderer {
	sceneFontOnce.Do(func() {
		sceneRegularSource, sceneFontPath, sceneFontLoadError = firstSceneFont(regularSceneFontPaths)
		if sceneFontLoadError != nil {
			return
		}
		var err error
		sceneBoldSource, _, err = firstSceneFont(boldSceneFontPaths)
		if err != nil {
			sceneBoldSource = sceneRegularSource
			sceneSyntheticBold = true
		}
	})
	renderer := &sceneTextRenderer{
		fontPath: sceneFontPath,
		fontError: sceneFontLoadError,
		syntheticBold: sceneSyntheticBold,
	}
	if sceneFontLoadError != nil {
		return renderer
	}
	renderer.normalFace = &text.GoTextFace{Source: sceneRegularSource, Size: delphiDefaultFontPixels}
	renderer.buttonFace = &text.GoTextFace{Source: sceneBoldSource, Size: delphiButtonFontPixels}
	return renderer
}

func firstSceneFont(paths []string) (*text.GoTextFaceSource, string, error) {
	var lastErr error
	for _, path := range paths {
		data, err := os.ReadFile(path)
		if err != nil {
			lastErr = err
			continue
		}
		source, err := text.NewGoTextFaceSource(bytes.NewReader(data))
		if err == nil {
			return source, path, nil
		}
		collection, collectionErr := text.NewGoTextFaceSourcesFromCollection(bytes.NewReader(data))
		if collectionErr == nil && len(collection) > 0 {
			return collection[0], path, nil
		}
		lastErr = fmt.Errorf("parse %s: %v; collection: %v", path, err, collectionErr)
	}
	if lastErr == nil {
		lastErr = fmt.Errorf("no CJK system font found")
	}
	return nil, "", fmt.Errorf("scene text: %w", lastErr)
}

func (r *sceneTextRenderer) drawAt(dst *ebiten.Image, value string, x, y float64, face *text.GoTextFace, tint color.Color) {
	r.options.GeoM.Reset()
	r.options.GeoM.Translate(x, y)
	r.options.ColorScale.Reset()
	r.options.ColorScale.ScaleWithColor(tint)
	text.Draw(dst, value, face, &r.options)
}

// drawOutlinedText mirrors ClFunc.BoldTextOut: four one-pixel black outline
// passes followed by the foreground TextOut pass.
func (r *sceneTextRenderer) drawOutlinedText(dst *ebiten.Image, value string, x, y float64, face *text.GoTextFace, tint color.Color, syntheticBold bool) {
	if r == nil || face == nil || value == "" {
		return
	}
	black := color.RGBA{A: 255}
	r.drawAt(dst, value, x-1, y, face, black)
	r.drawAt(dst, value, x+1, y, face, black)
	r.drawAt(dst, value, x, y-1, face, black)
	r.drawAt(dst, value, x, y+1, face, black)
	r.drawAt(dst, value, x, y, face, tint)
	if syntheticBold {
		r.drawAt(dst, value, x+0.5, y, face, tint)
	}
}

func (g *Game) drawServerButtonText(screen *ebiten.Image, name string, x, y, width, height int) {
	if g.sceneText == nil || g.sceneText.buttonFace == nil || name == "" {
		return
	}
	w, h := text.Measure(name, g.sceneText.buttonFace, 0)
	originX := float64(x) + (float64(width)-w)/2
	originY := float64(y) + (float64(height)-h)/2
	g.sceneText.drawOutlinedText(screen, name, originX, originY, g.sceneText.buttonFace,
		color.RGBA{R: 255, G: 255, B: 128, A: 255}, g.sceneText.syntheticBold)
}

func (g *Game) drawCharacterSelectionText(screen *ebiten.Image) {
	if g.sceneText == nil || g.sceneText.normalFace == nil {
		return
	}
	g.mu.RLock()
	controller := g.controller
	g.mu.RUnlock()
	if controller == nil {
		return
	}
	slots := controller.Characters()
	for index, slot := range slots {
		if !slot.Valid || slot.Name == "" {
			continue
		}
		x, nameY, levelY, jobY := characterInfoTextAnchors(index)
		g.sceneText.drawOutlinedText(screen, slot.Name, float64(x), float64(nameY),
			g.sceneText.normalFace, color.White, false)
		g.sceneText.drawOutlinedText(screen, strconv.Itoa(slot.Level), float64(x), float64(levelY),
			g.sceneText.normalFace, color.White, false)
		g.sceneText.drawOutlinedText(screen, characterJobName(slot.Job), float64(x), float64(jobY),
			g.sceneText.normalFace, color.White, false)
	}
	serverName := controller.SelectedServer()
	if serverName != "" {
		width, _ := text.Measure(serverName, g.sceneText.normalFace, 0)
		x := (float64(loginui.ScreenWidth) - width) / 2
		g.sceneText.drawOutlinedText(screen, serverName, x, 7, g.sceneText.normalFace, color.White, false)
	}
}

func characterInfoTextAnchors(slot int) (x, nameY, levelY, jobY int) {
	if slot == 1 {
		return 671, 495, 524, 554
	}
	return 117, 493, 522, 552
}

// These names are the pinned MShare.pas defaults. The original client may
// override them through its user configuration; config-driven overrides are
// not yet exposed by the Android client.
func characterJobName(job int) string {
	switch job {
	case 0:
		return "战士"
	case 1:
		return "魔法师"
	case 2:
		return "道士"
	default:
		return "未知"
	}
}
