// Trames patch: on SIGTERM / SIGINT close the MASQUE session (QUIC
// CONNECTION_CLOSE / TLS close) before exiting.
package cmd

import (
	"log"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/Diniboy1123/usque/api"
)

func init() {
	ch := make(chan os.Signal, 1)
	signal.Notify(ch, syscall.SIGTERM, syscall.SIGINT)
	go func() {
		<-ch
		log.Println("Closing MASQUE session")
		done := make(chan struct{})
		go func() { api.CloseActive(); close(done) }()
		select {
		case <-done:
		case <-time.After(800 * time.Millisecond):
		}
		os.Exit(0)
	}()
}
