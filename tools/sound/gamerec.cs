// gamerec: records what ONE process sends to the speakers (Windows process loopback), nothing else on the machine.
// Dev tool for measuring real in-game loudness. Build (no install needed):
//   C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe /nologo /platform:x64 /out:gamerec.exe gamerec.cs
// Use: gamerec.exe <pid> <seconds> <out.wav>     (48 kHz stereo float; before the Windows master volume)
using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Threading;

[ComImport, Guid("94ea2b94-e9cc-49e0-c0ff-ee64ca8f5b90"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IAgileObject { }

[ComImport, Guid("41D949AB-9862-444A-80F6-C261334DA5EB"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IHandler { void ActivateCompleted(IOperation op); }

[ComImport, Guid("72A22D78-CDE4-431D-B8CC-843A71199B6D"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IOperation { void GetActivateResult(out int hr, [MarshalAs(UnmanagedType.IUnknown)] out object o); }

[ComImport, Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IAudioClient {
    void Initialize(int mode, uint flags, long buffer, long period, IntPtr format, IntPtr session);
    void GetBufferSize(out uint n);
    void GetStreamLatency(out long l);
    void GetCurrentPadding(out uint n);
    [PreserveSig] int IsFormatSupported(int mode, IntPtr f, out IntPtr closest);
    void GetMixFormat(out IntPtr f);
    void GetDevicePeriod(out long d, out long m);
    void Start();
    void Stop();
    void Reset();
    void SetEventHandle(IntPtr h);
    void GetService([In] ref Guid iid, [MarshalAs(UnmanagedType.IUnknown)] out object o);
}

[ComImport, Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ICapture {
    [PreserveSig] int GetBuffer(out IntPtr data, out uint frames, out uint flags, out ulong pos, out ulong qpc);
    void ReleaseBuffer(uint frames);
    void GetNextPacketSize(out uint frames);
}

class Handler : IHandler, IAgileObject {
    public ManualResetEvent Done = new ManualResetEvent(false);
    public void ActivateCompleted(IOperation op) { Done.Set(); }
}

static class GameRec {
    [DllImport("Mmdevapi.dll", ExactSpelling = true, PreserveSig = false)]
    static extern void ActivateAudioInterfaceAsync([MarshalAs(UnmanagedType.LPWStr)] string path, [In] ref Guid iid,
        IntPtr activation, IHandler handler, out IOperation op);

    [MTAThread]
    static int Main(string[] a) {
        int pid = int.Parse(a[0]);
        double seconds = double.Parse(a[1], System.Globalization.CultureInfo.InvariantCulture);
        IntPtr par = Marshal.AllocHGlobal(12); // AUDIOCLIENT_ACTIVATION_PARAMS: process loopback, include child processes
        Marshal.WriteInt32(par, 0, 1); Marshal.WriteInt32(par, 4, pid); Marshal.WriteInt32(par, 8, 0);
        IntPtr pv = Marshal.AllocHGlobal(24); // PROPVARIANT, VT_BLOB
        for (int i = 0; i < 24; i += 4) Marshal.WriteInt32(pv, i, 0);
        Marshal.WriteInt16(pv, 0, 65); Marshal.WriteInt32(pv, 8, 12); Marshal.WriteIntPtr(pv, 16, par);
        Guid iid = typeof(IAudioClient).GUID;
        Handler h = new Handler(); IOperation op;
        ActivateAudioInterfaceAsync("VAD\\Process_Loopback", ref iid, pv, h, out op);
        if (!h.Done.WaitOne(5000)) { Console.Error.WriteLine("activation timed out"); return 1; }
        int hr; object o; op.GetActivateResult(out hr, out o); Marshal.ThrowExceptionForHR(hr);
        IAudioClient client = (IAudioClient) o;
        IntPtr f = Marshal.AllocHGlobal(18); // WAVEFORMATEX: float32 stereo 48 kHz
        Marshal.WriteInt16(f, 0, 3); Marshal.WriteInt16(f, 2, 2); Marshal.WriteInt32(f, 4, 48000);
        Marshal.WriteInt32(f, 8, 48000 * 8); Marshal.WriteInt16(f, 12, 8); Marshal.WriteInt16(f, 14, 32); Marshal.WriteInt16(f, 16, 0);
        client.Initialize(0, 0x00020000 | 0x00040000, 2000000, 0, f, IntPtr.Zero); // LOOPBACK | EVENTCALLBACK
        AutoResetEvent ev = new AutoResetEvent(false);
        client.SetEventHandle(ev.SafeWaitHandle.DangerousGetHandle());
        Guid cg = typeof(ICapture).GUID; object co; client.GetService(ref cg, out co);
        ICapture cap = (ICapture) co;
        long want = (long) (seconds * 48000), got = 0;
        using (BinaryWriter w = new BinaryWriter(File.Create(a[2]))) {
            uint bytes = (uint) (want * 8);
            w.Write(new char[] {'R','I','F','F'}); w.Write(36 + bytes); w.Write(new char[] {'W','A','V','E','f','m','t',' '});
            w.Write(16); w.Write((short) 3); w.Write((short) 2); w.Write(48000); w.Write(48000 * 8); w.Write((short) 8); w.Write((short) 32);
            w.Write(new char[] {'d','a','t','a'}); w.Write(bytes);
            client.Start();
            DateTime limit = DateTime.UtcNow.AddSeconds(seconds + 3);
            while (got < want && DateTime.UtcNow < limit) {
                ev.WaitOne(200);
                uint n; cap.GetNextPacketSize(out n);
                while (n > 0 && got < want) {
                    IntPtr d; uint fr, fl; ulong p, q;
                    Marshal.ThrowExceptionForHR(cap.GetBuffer(out d, out fr, out fl, out p, out q));
                    byte[] b = new byte[fr * 8];
                    if ((fl & 2) == 0) Marshal.Copy(d, b, 0, b.Length);
                    cap.ReleaseBuffer(fr);
                    int k = (int) Math.Min(fr, want - got);
                    w.Write(b, 0, k * 8); got += k;
                    cap.GetNextPacketSize(out n);
                }
            }
            client.Stop();
            for (; got < want; got++) w.Write(0L); // nothing was playing: silence
        }
        return 0;
    }
}
