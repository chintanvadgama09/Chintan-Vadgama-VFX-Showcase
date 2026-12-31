# TV Stream

Puts your PC's screen (or one window) on a Google TV, Android TV or Chromecast over Wi-Fi, with little lag. Nothing to install on the TV, and nothing to install on the PC: it's one small exe for Windows 10 and 11.

## Use it

1. Open `TV Stream.exe`. It finds the TV by itself.
2. Pick a screen or a window under **Show**.
3. Press **Start streaming**.

Every setting can be changed while streaming.

| Preset | For | Delay |
|---|---|---|
| Balanced | A bit of everything | 100 ms |
| Games | The least lag | 50 ms |
| Movies | The best picture | 300 ms |
| Desktop | Sharp text | 80 ms |

**If it stutters:** raise Delay a little, or lower Picture quality. 5 GHz Wi-Fi helps a lot, and a network cable to the PC or TV helps most.

**For the least lag:** also turn on Game Mode on the TV. The delay shown in the app doesn't include the TV's own picture processing.

**If the TV isn't found:** both need to be on the same Wi-Fi (not a guest network), and a VPN on the PC can hide it. You can also type the TV's IP address.

**Protected video** (Netflix, Prime and so on) shows up black. Windows doesn't let any app capture it.

## How it works

Casting a video the usual way buffers for several seconds. This uses the screen mirroring built into every Cast device, the same one Chrome uses, but with its own faster PC side:

1. **Capture:** Windows Graphics Capture, straight on the graphics card.
2. **Scale and encode:** the card's own video hardware (NVIDIA, Intel or AMD), H.264 or HEVC. About 6–10 ms.
3. **Send:** encrypted Cast RTP over UDP. The TV reports which pieces it missed and only those are sent again.
4. **Adapt:** the bitrate drops when the TV falls behind and climbs back afterwards.

Sound is recorded from what the PC plays and sent as AAC. It needs about 110 ms, so with a shorter Delay it runs slightly behind the picture.

| File | What's in it |
|---|---|
| `src/App.cs`, `src/Window.xaml` | The window |
| `src/Streamer.cs` | Runs a stream, adapts to the Wi-Fi |
| `src/Capture.cs`, `src/Sound.cs` | Screen and sound |
| `src/Encoders.cs`, `src/Com.cs` | Hardware video encoders, AAC, Direct3D |
| `src/Cast.cs`, `src/Rtp.cs` | Finding and controlling the TV, sending the stream |

## Build

```powershell
powershell -ExecutionPolicy Bypass -File build.ps1
```

Needs the .NET SDK for its compiler. No packages are downloaded.

To log a stream's numbers without the window:

```powershell
& ".\TV Stream.exe" --test 20 C:\Temp\run 192.168.1.20 Delay=60 Hevc=true
```

This writes `run.log`, and the encoded picture and sound next to it. Use `none` as the address to leave the TV out.
