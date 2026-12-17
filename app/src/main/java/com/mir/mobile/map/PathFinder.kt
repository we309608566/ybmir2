package com.mir.mobile.map

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.min

/** A* eight-way grid; costs aligned to Crystal Client/MirObjects/PathFinder.cs. */
class PathFinder(private val width:Int,private val height:Int,private val walkable:(Int,Int)->Boolean) {
    private data class Node(val x:Int,val y:Int,var g:Int,var h:Int,val parent:Node?) { val f get()=g+h }
    private fun heuristic(x:Int,y:Int,tx:Int,ty:Int):Int { val dx=abs(tx-x); val dy=abs(ty-y); return 14*min(dx,dy)+10*abs(dx-dy) }
    fun findPath(sx:Int,sy:Int,tx:Int,ty:Int,maxNodes:Int=4096):List<Pair<Int,Int>>? {
        if(maxNodes<=0||!inside(sx,sy)||!inside(tx,ty)||!walkable(tx,ty))return null
        val open=PriorityQueue<Node>(compareBy<Node>{it.f}.thenBy{it.h}); val best=HashMap<Long,Int>(); val closed=HashSet<Long>()
        fun key(x:Int,y:Int)=y.toLong()*width+x
        open+=Node(sx,sy,0,heuristic(sx,sy,tx,ty),null); best[key(sx,sy)]=0
        var visited=0
        while(open.isNotEmpty()&&visited++<width*height) {
            val n=open.poll(); val k=key(n.x,n.y); if(!closed.add(k))continue
            if(n.x==tx&&n.y==ty) {
                val path=mutableListOf<Pair<Int,Int>>(); var c:Node?=n
                while(c!=null){path+=c.x to c.y;c=c.parent}
                val result=path.asReversed()
                return if(result.size-1<=maxNodes)result else null
            }
            for(dy in -1..1)for(dx in -1..1) {
                if(dx==0&&dy==0)continue
                val x=n.x+dx; val y=n.y+dy; val nk=key(x,y)
                if(!inside(x,y)||!walkable(x,y)||nk in closed)continue
                val ng=n.g+if(dx!=0&&dy!=0)14 else 10
                if(ng<(best[nk]?:Int.MAX_VALUE)){best[nk]=ng;open+=Node(x,y,ng,heuristic(x,y,tx,ty),n)}
            }
        }
        return null
    }
    private fun inside(x:Int,y:Int)=x in 0 until width&&y in 0 until height
}