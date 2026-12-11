import math
class JR:
    def __init__(s, seed): s.seed=(seed ^ 0x5DEECE66D) & ((1<<48)-1)
    def next(s,b):
        s.seed=(s.seed*0x5DEECE66D+0xB)&((1<<48)-1); r=s.seed>>(48-b)
        return r-(1<<b) if r>=(1<<(b-1)) else r
    def nextDouble(s): return (((s.next(26)&((1<<26)-1))<<27)+(s.next(27)&((1<<27)-1)))*(1.0/(1<<53))
    def nextLong(s):
        hi=s.next(32); lo=s.next(32); v=((hi<<32)+lo) & ((1<<64)-1)
        return v-(1<<64) if v>=(1<<63) else v
def jround(x): return math.floor(x+0.5)
def rings(seed, distance, spread, count):
    r=JR(seed); angle=r.nextDouble()*math.pi*2; pic=0; circle=0; out=[]
    for i in range(count):
        dist=(4*distance+distance*circle*6)+(r.nextDouble()-0.5)*(distance*2.5)
        x=int(jround(math.cos(angle)*dist)); z=int(jround(math.sin(angle)*dist))
        r.nextLong()
        out.append((x,z))
        angle+=math.pi*2/spread
        pic+=1
        if pic==spread:
            pic=0; circle+=1; spread+=2*spread//(circle+1); spread=min(spread,count-i); angle+=r.nextDouble()*math.pi*2
    return out
print(rings(12345,32,3,12))
print(rings(-4172144997902289642,32,3,4))
