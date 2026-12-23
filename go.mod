module github.com/we309608566/ybmir2

go 1.26

require (
	github.com/guozi9999/marfago v0.0.0
	github.com/hajimehoshi/ebiten/v2 v2.10.7
	github.com/ebitengine/gomobile v0.0.0-20260820040257-d11f821a26a6
)

tool github.com/ebitengine/gomobile/cmd/gobind

replace github.com/guozi9999/marfago => ./third_party/marfago
