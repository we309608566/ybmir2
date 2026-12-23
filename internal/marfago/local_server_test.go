package marfago

import (
	"testing"

	"github.com/we309608566/ybmir2/internal/dualruntime"
)

func TestLocalServerImplementsDualRuntimeServer(t *testing.T) {
	var _ dualruntime.Server = (*LocalServer)(nil)
}
