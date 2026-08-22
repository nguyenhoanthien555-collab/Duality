"""Vanilla HumanoidModel armour UV map for a 64x32 layer sheet (Forge 1.20.1)."""
def box(ox,oy,w,h,d):
    return {'top':(ox+d,oy,w,d),'bottom':(ox+d+w,oy,w,d),
            'right':(ox,oy+d,d,h),'front':(ox+d,oy+d,w,h),
            'left':(ox+d+w,oy+d,d,h),'back':(ox+d+w+d,oy+d,w,h)}
HEAD  = box(0,0,8,8,8)      # texOffs(0,0)   8x8x8
HAT   = box(32,0,8,8,8)     # texOffs(32,0)  8x8x8 +0.5 deformation
BODY  = box(16,16,8,12,4)   # texOffs(16,16) 8x12x4
ARM   = box(40,16,4,12,4)   # texOffs(40,16) 4x12x4  (both arms, left mirrored)
LEG   = box(0,16,4,12,4)    # texOffs(0,16)  4x12x4  (both legs, left mirrored)
PARTS = {'head':HEAD,'hat':HAT,'body':BODY,'arm':ARM,'leg':LEG}
# Which parts each layer file actually renders
LAYER1_PARTS = ['head','hat','body','arm','leg']   # helmet, chestplate+arms, boots(leg)
LAYER2_PARTS = ['body','leg']                      # leggings: waist + thighs/shins
def used_pixels(parts):
    s=set()
    for p in parts:
        for f,(x,y,w,h) in PARTS[p].items():
            for yy in range(y,y+h):
                for xx in range(x,x+w): s.add((xx,yy))
    return s
