package main

import (
    "encoding/binary"
    "fmt"
    "io"
    "net"
    "strings"
    "time"

    "golang.org/x/text/encoding/simplifiedchinese"
    "golang.org/x/text/transform"
)

const (
    pktLoginReq byte = 0x01
    pktLoginAck byte = 0x02
)

func main() {
    ln, err := net.Listen("tcp", ":5000")
    if err != nil { panic(err) }
    fmt.Println("gateway listen :5000")
    for {
        conn, err := ln.Accept()
        if err != nil { fmt.Println("accept:", err); continue }
        go handleConn(conn)
    }
}

func handleConn(c net.Conn) {
    defer c.Close()
    _ = c.SetDeadline(time.Now().Add(2 * time.Minute))
    for {
        var header [2]byte
        if _, err := io.ReadFull(c, header[:]); err != nil { return }
        n := int(binary.LittleEndian.Uint16(header[:]))
        if n < 1 || n > 4096 { fmt.Println("invalid packet length:", n); return }
        packet := make([]byte, n)
        if _, err := io.ReadFull(c, packet); err != nil { return }
        if packet[0] != pktLoginReq { fmt.Printf("unsupported packet id=%d\n", packet[0]); continue }
        if len(packet) != 33 {
            fmt.Println("invalid login body length:", len(packet)-1)
            if err := sendPacket(c, pktLoginAck, []byte{0}); err != nil { return }
            continue
        }
        accountBytes, _, errA := transform.Bytes(simplifiedchinese.GBK.NewDecoder(), packet[1:17])
        passwordBytes, _, errP := transform.Bytes(simplifiedchinese.GBK.NewDecoder(), packet[17:33])
        if errA != nil || errP != nil {
            fmt.Println("GBK decode failed")
            if err := sendPacket(c, pktLoginAck, []byte{0}); err != nil { return }
            continue
        }
        account := strings.TrimRight(string(accountBytes), "\x00")
        password := strings.TrimRight(string(passwordBytes), "\x00")
        fmt.Printf("login req account=%q password=%q\n", account, password)
        result := byte(0)
        if account == "test" && password == "1234" { result = 1 }
        if err := sendPacket(c, pktLoginAck, []byte{result}); err != nil {
            fmt.Println("send ack:", err)
            return
        }
    }
}

func sendPacket(c net.Conn, id byte, body []byte) error {
    n := 1 + len(body)
    out := make([]byte, 2+n)
    binary.LittleEndian.PutUint16(out[:2], uint16(n))
    out[2] = id
    copy(out[3:], body)
    _ = c.SetWriteDeadline(time.Now().Add(5 * time.Second))
    for written := 0; written < len(out); {
        n, err := c.Write(out[written:])
        if err != nil { return err }
        if n == 0 { return io.ErrUnexpectedEOF }
        written += n
    }
    return nil
}
