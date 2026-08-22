"""Render Duality armour layer sheets as paper-doll previews + upscaled nets.

Reads 64x32 armour layer sheets and composites them onto a front/back view of the
vanilla humanoid model so the silhouette can actually be judged. Writes only to
build/visual-preview/.
"""
import os, sys
from PIL import Image

# --- vanilla 64x32 net -------------------------------------------------------
HEAD = dict(top=(8,0,8,8), bottom=(16,0,8,8), right=(0,8,8,8), front=(8,8,8,8),
            left=(16,8,8,8), back=(24,8,8,8))
HAT  = {k:(x+32,y,w,h) for k,(x,y,w,h) in HEAD.items()}
BODY = dict(top=(20,16,8,4), bottom=(28,16,8,4), right=(16,20,4,12),
            front=(20,20,8,12), left=(28,20,4,12), back=(32,20,8,12))
ARM  = dict(top=(44,16,4,4), bottom=(48,16,4,4), right=(40,20,4,12),
            front=(44,20,4,12), left=(48,20,4,12), back=(52,20,4,12))
LEG  = dict(top=(4,16,4,4), bottom=(8,16,4,4), right=(0,20,4,12),
            front=(4,20,4,12), left=(8,20,4,12), back=(12,20,4,12))

def crop(img, box):
    x,y,w,h = box
    return img.crop((x,y,x+w,y+h))

def paste(dst, src, xy):
    dst.alpha_composite(src.convert("RGBA"), xy)

SKIN = (222, 178, 142, 255)
SKIN_D = (188, 143, 110, 255)

def doll(l1, l2, face="front"):
    """16x32 model-unit front (or back) view with armour composited on."""
    c = Image.new("RGBA", (18, 34), (0,0,0,0))
    ox, oy = 1, 1
    # bare body underneath, so armour coverage is visible as coverage
    body_boxes = [(ox+4,oy+0,8,8), (ox+4,oy+8,8,12), (ox+0,oy+8,4,12),
                  (ox+12,oy+8,4,12), (ox+4,oy+20,4,12), (ox+8,oy+20,4,12)]
    for (x,y,w,h) in body_boxes:
        c.paste(SKIN, (x,y,x+w,y+h))
        c.paste(SKIN_D, (x,y+h-1,x+w,y+h))
    f = face
    mir = Image.FLIP_LEFT_RIGHT
    # leggings (inner layer) first
    paste(c, crop(l2, BODY[f]), (ox+4, oy+8))
    paste(c, crop(l2, LEG[f]),  (ox+4, oy+20))
    paste(c, crop(l2, LEG[f]).transpose(mir), (ox+8, oy+20))
    # outer layer: boots, chest, arms, helmet
    paste(c, crop(l1, LEG[f]),  (ox+4, oy+20))
    paste(c, crop(l1, LEG[f]).transpose(mir), (ox+8, oy+20))
    paste(c, crop(l1, BODY[f]), (ox+4, oy+8))
    paste(c, crop(l1, ARM[f]),  (ox+0, oy+8))
    paste(c, crop(l1, ARM[f]).transpose(mir), (ox+12, oy+8))
    paste(c, crop(l1, HEAD[f]), (ox+4, oy+0))
    # The hat box is the same 8x8 net stretched over a shell half a unit proud of
    # the skull, so at one pixel per unit it lands co-planar and simply draws on
    # top.  Treat the head face as the helmet body and the hat face as its outer
    # detail; that is the order the game composites them in.
    paste(c, crop(l1, HAT[f]), (ox+4, oy+0))
    return c

def label(img, text, scale):
    return img  # labels drawn by caller grid

def upscale(img, s):
    return img.resize((img.width*s, img.height*s), Image.NEAREST)

def checker(w, h, s=4):
    b = Image.new("RGBA", (w,h), (58,58,64,255))
    for y in range(0,h,s):
        for x in range(0,w,s):
            if ((x//s)+(y//s)) % 2 == 0:
                b.paste((72,72,80,255), (x,y,min(x+s,w),min(y+s,h)))
    return b

LADDER = ["gilded","reinforced_iron","reinforced_diamond","reinforced_netherite",
          "celestial","equilibrium","unholy",
          "heavy_celestial","heavy_equilibrium","heavy_unholy","eclipse"]
ANIMATED = {"celestial","equilibrium","unholy","heavy_celestial",
            "heavy_equilibrium","heavy_unholy","eclipse"}

def sheet_path(root, tier, layer, frame=0):
    if tier in ANIMATED:
        return os.path.join(root, f"{tier}_layer_{layer}_{frame}.png")
    return os.path.join(root, f"{tier}_layer_{layer}.png")

def present(root, tier):
    return os.path.isfile(sheet_path(root, tier, 1)) and os.path.isfile(sheet_path(root, tier, 2))

ONLY = None

def shipped(root):
    pool = [t for t in LADDER if ONLY is None or t in ONLY]
    return [t for t in pool if present(root, t)]

def side(l1, l2, which="right"):
    """16x34 profile view so the pauldron and greave silhouette can be judged."""
    c = Image.new("RGBA", (14, 34), (0,0,0,0))
    ox, oy = 3, 1
    for (x,y,w,h) in [(ox+0,oy+0,8,8), (ox+2,oy+8,4,12), (ox+2,oy+20,4,12)]:
        c.paste(SKIN, (x,y,x+w,y+h))
        c.paste(SKIN_D, (x,y+h-1,x+w,y+h))
    f = which
    paste(c, crop(l2, BODY[f]), (ox+2, oy+8))
    paste(c, crop(l2, LEG[f]),  (ox+2, oy+20))
    paste(c, crop(l1, LEG[f]),  (ox+2, oy+20))
    paste(c, crop(l1, BODY[f]), (ox+2, oy+8))
    paste(c, crop(l1, ARM[f]),  (ox+1, oy+8))
    paste(c, crop(l1, HEAD[f]), (ox+0, oy+0))
    paste(c, crop(l1, HAT[f]), (ox+0, oy+0))
    return c

def zoom(root, tier, out, scale=14):
    from PIL import ImageDraw
    l1 = Image.open(sheet_path(root, tier, 1)).convert("RGBA")
    l2 = Image.open(sheet_path(root, tier, 2)).convert("RGBA")
    views = [("front", upscale(doll(l1,l2,"front"), scale)),
             ("back",  upscale(doll(l1,l2,"back"),  scale)),
             ("right", upscale(side(l1,l2,"right"), scale)),
             ("left",  upscale(side(l1,l2,"left"),  scale))]
    W = sum(v.width+10 for _,v in views) + 8
    H = views[0][1].height + 22
    img = checker(W, H, 8)
    d = ImageDraw.Draw(img)
    x = 4
    for name, v in views:
        d.text((x+2, 2), "%s %s" % (tier, name), fill=(255,255,255,255))
        img.alpha_composite(v, (x, 18))
        x += v.width + 10
    img.save(out)
    print("wrote", out, img.size)

def icons(root, out, scale=6):
    """The four inventory sprites of every shipped tier, frame zero, upscaled."""
    from PIL import ImageDraw
    items = os.path.join(os.path.dirname(os.path.dirname(root)), "item")
    tiers = shipped(root)
    pieces = ["helmet","chestplate","leggings","boots"]
    cell = 16*scale + 6
    W = len(pieces)*cell + 150
    H = len(tiers)*cell + 8
    img = checker(W, H, 8)
    d = ImageDraw.Draw(img)
    for row, tier in enumerate(tiers):
        cy = 4 + row*cell
        d.text((6, cy + cell//2 - 6), tier, fill=(255,255,255,255))
        for col, piece in enumerate(pieces):
            f = os.path.join(items, f"{tier}_{piece}.png")
            if not os.path.isfile(f):
                continue
            sprite = Image.open(f).convert("RGBA").crop((0,0,16,16))
            img.alpha_composite(upscale(sprite, scale), (146 + col*cell, cy))
    img.save(out)
    print("wrote", out, img.size)

def contact(root, out, scale=7):
    cells = []
    for tier in shipped(root):
        l1 = Image.open(sheet_path(root, tier, 1)).convert("RGBA")
        l2 = Image.open(sheet_path(root, tier, 2)).convert("RGBA")
        cells.append((tier, upscale(doll(l1,l2,"front"), scale),
                            upscale(doll(l1,l2,"back"), scale)))
    cw = cells[0][1].width*2 + 8
    ch = cells[0][1].height + 14
    cols = min(6, len(cells))
    rows = (len(cells)+cols-1)//cols
    W, H = cols*cw + 8, rows*ch + 8
    img = checker(W,H,8)
    from PIL import ImageDraw
    d = ImageDraw.Draw(img)
    for i,(tier,fr,bk) in enumerate(cells):
        cx = 4 + (i%cols)*cw
        cy = 4 + (i//cols)*ch
        img.alpha_composite(fr, (cx, cy+12))
        img.alpha_composite(bk, (cx+fr.width+8, cy+12))
        d.text((cx+2, cy+1), tier, fill=(255,255,255,255))
    img.save(out)
    print("wrote", out, img.size)

def nets(root, out, scale=6):
    from PIL import ImageDraw
    rows = []
    for tier in shipped(root):
        l1 = Image.open(sheet_path(root, tier, 1)).convert("RGBA")
        l2 = Image.open(sheet_path(root, tier, 2)).convert("RGBA")
        rows.append((tier, upscale(l1,scale), upscale(l2,scale)))
    cw = 64*scale*2 + 12
    ch = 32*scale + 14
    W, H = cw + 8, len(rows)*ch + 8
    img = checker(W,H,8)
    d = ImageDraw.Draw(img)
    for i,(tier,a,b) in enumerate(rows):
        cy = 4 + i*ch
        img.alpha_composite(a, (4, cy+12))
        img.alpha_composite(b, (4+a.width+12, cy+12))
        d.text((6, cy+1), tier+"   layer 1 / layer 2", fill=(255,255,255,255))
    img.save(out)
    print("wrote", out, img.size)

if __name__ == "__main__":
    argv = sys.argv[1:]
    if "--only" in argv:
        i = argv.index("--only")
        ONLY = set(argv[i+1].split(","))
        del argv[i:i+2]
    positional = [a for a in argv if not a.startswith("--")]
    root = positional[0] if positional else "src/main/resources/assets/duality/textures/models/armor"
    if os.path.isdir(os.path.join(root, "models", "armor")):
        root = os.path.join(root, "models", "armor")
    outdir = positional[1] if len(positional) > 1 else "build/visual-preview/review"
    os.makedirs(outdir, exist_ok=True)
    tiers = shipped(root)
    if not tiers:
        sys.exit("no armour sheets found under " + root)
    contact(root, os.path.join(outdir, "dolls.png"))
    nets(root, os.path.join(outdir, "nets.png"))
    icons(root, os.path.join(outdir, "icons.png"))
    if len(tiers) == 1:
        zoom(root, tiers[0], os.path.join(outdir, "zoom.png"))
