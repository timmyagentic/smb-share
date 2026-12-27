import AppKit
import SwiftUI
import Vision

@main struct Render {
    @MainActor static func main() throws {
        NSApplication.shared.setActivationPolicy(.prohibited)
        let root = URL(fileURLWithPath: CommandLine.arguments[1])
        func write(_ image:NSImage,_ name:String) throws {
            let bitmap = NSBitmapImageRep(data:image.tiffRepresentation!)!
            try bitmap.representation(using:.png,properties:[:])!.write(to:root.appendingPathComponent(name))
        }
        if CommandLine.arguments.contains("--icon") {
            for n in [16,32,128,256,512] {
                for scale in [1,2] {
                    let dim=CGFloat(n*scale)
                    let img=NSImage(size:NSSize(width:dim,height:dim))
                    img.lockFocus()
                    let t=NSAffineTransform()
                    t.scale(by:dim/100); t.concat()
                    NSColor(srgbRed:0.09,green:0.36,blue:0.26,alpha:1).setFill()
                    NSBezierPath(roundedRect:NSRect(x:7,y:7,width:86,height:86),xRadius:19,yRadius:19).fill()
                    NSColor.white.setStroke()
                    let display=NSBezierPath(roundedRect:NSRect(x:22,y:34,width:56,height:37),xRadius:4,yRadius:4)
                    display.lineWidth=4;display.stroke()
                    let p=NSBezierPath()
                    p.lineWidth=4;p.lineCapStyle = .round;p.lineJoinStyle = .round
                    p.move(to:NSPoint(x:50,y:34));p.line(to:NSPoint(x:50,y:25))
                    p.move(to:NSPoint(x:39,y:25));p.line(to:NSPoint(x:61,y:25))
                    p.move(to:NSPoint(x:50,y:44));p.line(to:NSPoint(x:50,y:61))
                    p.move(to:NSPoint(x:42,y:53));p.line(to:NSPoint(x:50,y:61));p.line(to:NSPoint(x:58,y:53))
                    p.stroke()
                    img.unlockFocus()
                    try write(img,"icon_\(n)x\(n)\(scale==2 ? "@2x":"").png")
                }
            }
            return
        }
        let view=NSHostingView(rootView:SetupView(preview:true).background(Color(nsColor:.windowBackgroundColor)))
        view.setFrameSize(view.fittingSize)
        view.layoutSubtreeIfNeeded()
        let bit=view.bitmapImageRepForCachingDisplay(in:view.bounds)!
        view.cacheDisplay(in:view.bounds,to:bit)
        try bit.representation(using:.png,properties:[:])!.write(to:root.appendingPathComponent("setup.png"))
        let code=Pairing.code(host:"192.168.1.4",account:"studio")
        let qr=Pairing.image(code)!
        let img=NSImage(size:NSSize(width:520,height:520))
        img.lockFocus()
        NSColor.white.setFill()
        NSRect(x:0,y:0,width:520,height:520).fill()
        qr.draw(in:NSRect(x:50,y:50,width:420,height:420))
        img.unlockFocus()
        let request=VNDetectBarcodesRequest()
        request.symbologies=[.qr]
        try VNImageRequestHandler(data:img.tiffRepresentation!).perform([request])
        guard request.results?.first?.payloadStringValue==code else { throw CocoaError(.fileReadCorruptFile) }
        print("Local QR round trip OK")
    }
}
