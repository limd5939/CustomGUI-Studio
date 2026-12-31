package dev.customgui;

import java.util.ArrayList;
import java.util.List;

/** All-or-nothing inventory exchange. Adapter.withCount must return a new independent stack. */
final class BulkExchangePlan {
    private BulkExchangePlan(){}
    interface Adapter<T>{
        boolean empty(T value);
        boolean same(T value,T prototype);
        int count(T value);
        T withCount(T value,int count);
        T emptyStack();
    }
    enum Status { OK, PAYMENT, SPACE, INVALID }
    record Result<T>(Status status,List<T> contents){}
    static <T> Result<T> plan(List<T> source,T cost,T reward,int pay,int receive,int max,Adapter<T> a){
        if(pay<1||receive<1||max<1||a.empty(cost)||a.empty(reward)||a.same(cost,reward))
            return new Result<>(Status.INVALID,List.of());
        var next=new ArrayList<>(source);
        int left=pay;
        for(int i=0;i<next.size()&&left>0;i++){
            T s=next.get(i);
            if(a.empty(s)||!a.same(s,cost))continue;
            int n=Math.min(left,a.count(s)),remaining=a.count(s)-n;
            next.set(i,remaining==0?a.emptyStack():a.withCount(s,remaining));left-=n;
        }
        if(left!=0)return new Result<>(Status.PAYMENT,List.of());
        left=receive;
        for(int i=0;i<next.size()&&left>0;i++){
            T s=next.get(i);
            if(a.empty(s)||!a.same(s,reward))continue;
            int n=Math.min(left,Math.max(0,max-a.count(s)));
            if(n>0)next.set(i,a.withCount(s,a.count(s)+n));
            left-=n;
        }
        for(int i=0;i<next.size()&&left>0;i++)if(a.empty(next.get(i))){
            int n=Math.min(left,max);next.set(i,a.withCount(reward,n));left-=n;
        }
        return left==0?new Result<>(Status.OK,List.copyOf(next)):new Result<>(Status.SPACE,List.of());
    }
}
