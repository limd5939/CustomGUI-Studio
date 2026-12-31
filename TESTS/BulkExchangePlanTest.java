package dev.customgui;

import java.util.*;
public class BulkExchangePlanTest {
    record S(String item,String tag,int count){}
    static S stack(String item,int number){return new S(item,"",number);}
    static final S EMPTY=stack("",0);
    static final BulkExchangePlan.Adapter<S> A=new BulkExchangePlan.Adapter<>(){
        public boolean empty(S s){return s.count()==0;}
        public boolean same(S s,S t){return s.item().equals(t.item())&&s.tag().equals(t.tag());}
        public int count(S s){return s.count();}
        public S withCount(S s,int n){return new S(s.item(),s.tag(),n);}
        public S emptyStack(){return EMPTY;}
    };
    static void check(boolean yes,String msg){if(!yes)throw new AssertionError(msg);}
    public static void main(String[] args){
        var cost=stack("emerald",1);var reward=stack("coal",1);
        var input=new ArrayList<>(List.of(stack("emerald",16),stack("coal",60),EMPTY));
        var result=BulkExchangePlan.plan(input,cost,reward,16,64,64,A);
        check(result.status()==BulkExchangePlan.Status.OK,"batch exchange");
        check(result.contents().equals(List.of(stack("coal",60),stack("coal",64),EMPTY)),"merge and free payment slot");
        check(input.equals(List.of(stack("emerald",16),stack("coal",60),EMPTY)),"original inventory untouched");
        var fail=BulkExchangePlan.plan(input,cost,reward,17,64,64,A);
        check(fail.status()==BulkExchangePlan.Status.PAYMENT&&fail.contents().isEmpty(),"insufficient payment rejects entire batch");
        var full=new ArrayList<>(List.of(stack("emerald",64),stack("coal",64)));
        check(BulkExchangePlan.plan(full,cost,reward,8,8,64,A).status()==BulkExchangePlan.Status.SPACE,"insufficient space rejects entire batch");
        check(full.get(0).count()==64,"no paid items removed on failure");
        check(BulkExchangePlan.plan(List.of(new S("emerald","named",64),EMPTY),cost,reward,1,8,64,A).status()==BulkExchangePlan.Status.PAYMENT,"exact tags only");
        var sold=BulkExchangePlan.plan(List.of(stack("coal",64),EMPTY),reward,cost,64,16,64,A);
        check(sold.status()==BulkExchangePlan.Status.OK&&sold.contents().equals(List.of(stack("emerald",16),EMPTY)),"bulk sell");
        System.out.println("BulkExchangePlanTest PASS");
    }
}
