package dev.customgui;

import java.util.*;
import static dev.customgui.Studio.*;

/** Local, read-only diagnostic pass. Warnings are not server authorization. */
final class LayoutDiagnostics {
    record Issue(String label,String detail){}
    static List<Issue> inspect(Layout l){
        var issues=new ArrayList<Issue>();
        Set<String> ids=new HashSet<>(),groups=new HashSet<>();
        Map<String,Integer> targets=new HashMap<>();
        for(var a:l.elements)if(a!=null){
            if(a.mediaId!=null&&!a.mediaId.isBlank())targets.merge(a.mediaId,1,Integer::sum);
            if(a.layerName!=null&&!a.layerName.isBlank()&&!Objects.equals(a.mediaId,a.layerName))targets.merge(a.layerName,1,Integer::sum);
        }
        Map<String,Folder> folders=new HashMap<>();
        for(var f:l.folders)if(f!=null){
            String key=f.page+":"+f.id;
            if(!groups.add(key))issues.add(new Issue("레이어 그룹 "+f.name,"그룹 ID 중복"));
            folders.putIfAbsent(key,f);
        }
        for(var f:l.folders)if(f!=null){
            Set<String> seen=new HashSet<>();
            Folder step=f;
            while(step!=null&&step.parent!=null&&!step.parent.isBlank()){
                if(!seen.add(step.page+":"+step.id)){issues.add(new Issue("레이어 그룹 "+f.name,"그룹 순환 연결"));break;}
                step=folders.get(step.page+":"+step.parent);
            }
        }
        Map<Element,List<Element>> templates=new IdentityHashMap<>();
        Set<Element> templateMembers=Collections.newSetFromMap(new IdentityHashMap<>());
        for(var a:l.elements)if(a!=null&&DynamicLayout.configured(a)){
            List<Element> cards;
            try{cards=DynamicLayout.template(l,a,a.dynamicTemplate);}
            catch(RuntimeException e){cards=List.of();}
            templates.put(a,cards);templateMembers.addAll(cards);
        }
        var quests=QuestCatalog.sanitize(l.quests);
        var products=ShopCatalog.sanitize(l.shopProducts);
        if(l.shopProducts!=null && products.size()!=l.shopProducts.size())
            issues.add(new Issue("상점 상품","유효하지 않거나 중복된 상품 ID"));
        if(!products.isEmpty()&&!l.elements.stream().anyMatch(a->a!=null&&"scroll".equals(a.type)&&ShopCatalog.SOURCE.equals(a.dynamicSource)&&a.dynamicClickable))
            issues.add(new Issue("상점 상품","클릭 가능한 상점 목록 연결 없음"));
        for(var product:products){
            if(product.directTrade()&&"거래 비활성".equals(QuickTrade.hint(product.buys(),product.sells(),product.quickMode())))
                issues.add(new Issue("상점 · "+product.title(),"즉시 거래 방향 비활성화"));
            var id=net.minecraft.resources.ResourceLocation.tryParse(product.itemId());
            if(id==null||!net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id))
                issues.add(new Issue("상점 · "+product.title(),"등록되지 않은 아이템 ID"));
        }
        var defaults=GuiVariables.sanitize(l.variableDefaults);
        if(l.variableDefaults==null||!defaults.equals(l.variableDefaults))issues.add(new Issue("GUI 변수","변수 이름 / 초기값 / 개수 오류"));
        Set<String> assets=new HashSet<>();
        if(l.variablePersistent!=null&&l.variablePersistent.stream().anyMatch(k->!defaults.containsKey(k)))issues.add(new Issue("GUI 변수","영구 저장 변수의 초기값이 없습니다"));
        Map<String,Element> byId=new HashMap<>();
        for(Element a:l.elements)if(a!=null&&a.mediaId!=null)byId.putIfAbsent(a.mediaId,a);
        for(Folder f:l.folders)if(f!=null&&f.parent!=null&&!f.parent.isBlank()&&(!groups.contains(f.page+":"+f.parent)||f.parent.equals(f.id)))issues.add(new Issue("레이어 그룹 "+f.name,"상위 그룹 연결 오류"));

        Set<String> sources=new HashSet<>(AddonClient.state());
        for(int i=0;i<l.elements.size();i++){
            var a=l.elements.get(i);
            if(a==null){issues.add(new Issue("요소 "+(i+1),"빈 요소 데이터"));continue;}
            String label="#"+(i+1)+" · "+(a.layerName==null||a.layerName.isBlank()?a.type:a.layerName);
            if(a.directTrade&&("slot".equals(a.type)||"button".equals(a.type))){
                Element target="slot".equals(a.type)?a:Studio.quickTarget(l,a);
                var product="button".equals(a.type)?ShopCatalog.find(l.shopProducts,a.quickCatalogId):null;
                if(target==null&&product==null)issues.add(new Issue(label,"즉시 거래 연결 상품 없음 또는 중복"));
                else if("거래 비활성".equals(QuickTrade.hint(product!=null?product.buys():target.buy,product!=null?product.sells():target.sell,a.quickMode)))
                    issues.add(new Issue(label,"즉시 거래 방향 비활성화"));
                if(templateMembers.contains(a)||a.page<0)issues.add(new Issue(label,"즉시 거래는 메인 GUI 요소만 지원"));
                if(a.clickEvents!=null&&!a.clickEvents.isEmpty() || a.inputControl!=null || a.targetPage!=0 || a.command!=null&&!a.command.isBlank() || "button".equals(a.type)&&Studio.mediaButton(a))
                    issues.add(new Issue(label,"즉시 거래는 기존 명령어 / 클릭 동작보다 우선합니다"));
            }
            if(a.w<=0||a.h<=0||a.w>4096||a.h>4096)issues.add(new Issue(label,"크기 범위 확인"));
            if(a.page>l.pages||a.targetPage>l.pages||a.targetPage< -2)issues.add(new Issue(label,"페이지 연결 확인"));
            if(a.mediaId==null||a.mediaId.isBlank()||!ids.add(a.mediaId))issues.add(new Issue(label,"요소 ID 누락 또는 중복"));
            if(a.layerGroup!=null&&!a.layerGroup.isBlank()&&!groups.contains(a.page+":"+a.layerGroup))issues.add(new Issue(label,"레이어 그룹 연결 누락"));
            if(a.visibility!=null&&a.visibility.active()&&(a.visibility.rules.size()>VisibilityRules.MAX||a.visibility.rules.stream().anyMatch(r->!VisibilityRules.valid(r))))issues.add(new Issue(label,"고급 표시 조건 값 오류"));
            if(a.visibility!=null&&a.visibility.active()&&a.visibility.rules.stream().anyMatch(r->r!=null&&"api".equals(r.type))){
                boolean inTemplate=templateMembers.contains(a);
                if(!inTemplate)issues.add(new Issue(label,"API 행 조건은 반복 카드 안에서만 동작"));
            }
            if(a.inputControl!=null&&(!"button".equals(a.type)||!FormInput.valid(a.inputControl)||!FormInput.initialCompatible(a.inputControl,defaults.get(a.inputControl.key))))issues.add(new Issue(label,"입력 요소 변수 / 초기값 연결 확인"));
            if(("text".equals(a.type)||"button".equals(a.type))&&GuiVariables.references(a.value).stream().anyMatch(k->!defaults.containsKey(k)))issues.add(new Issue(label,"표시 변수 누락"));
            if(a.visibility!=null&&a.visibility.active()&&a.visibility.rules.stream().anyMatch(r->r!=null&&"var".equals(r.type)&&!defaults.containsKey(r.key)))issues.add(new Issue(label,"표시 조건 변수 누락"));
            if(a.anchor!=null&&"linked".equals(a.anchor.mode)){
                Set<Element> seen=Collections.newSetFromMap(new IdentityHashMap<>());
                Element step=a;
                while(step!=null&&step.anchor!=null&&"linked".equals(step.anchor.mode)){
                    if(!seen.add(step)){issues.add(new Issue(label,"앵커 순환 연결"));break;}
                    Element next=byId.get(step.anchor.target);
                    if(next==null||next.page!=a.page){issues.add(new Issue(label,"앵커 대상 누락 또는 다른 페이지"));break;}
                    step=next;
                }
            }
            if(a.clickEvents!=null&&!a.clickEvents.isEmpty()){
                if(!ClickSequences.supports(a)||a.clickEvents.size()>32)issues.add(new Issue(label,"클릭 이벤트 지원 요소 / 개수 확인"));
                for(int step=0;step<a.clickEvents.size();step++){
                    var e=a.clickEvents.get(step);
                    if(!ClickSequences.valid(e,l.pages)||!ClickSequences.linked(e,defaults)){issues.add(new Issue(label,"클릭 이벤트 값 또는 페이지 오류"));continue;}
                    int skip="skip".equals(e.kind)?GuiVariables.skip(e.value):"if_var".equals(e.kind)?GuiVariables.branch(e.value).skip():0;
                    if(skip>a.clickEvents.size()-step-1)issues.add(new Issue(label,"분기 이동 범위가 이벤트 목록을 벗어납니다"));
                    if(ClickEventRules.target(e.kind)&&targets.getOrDefault(e.value,0)!=1)
                        issues.add(new Issue(label,"이벤트 대상 없음 또는 이름 중복: "+e.value));
                }
            }
            if(DynamicLayout.configured(a)){
                if(!DynamicLayout.usable(templates.get(a)))issues.add(new Issue(label,"반복 카드 템플릿 연결 확인"));
                if(!dev.customgui.api.DynamicListApi.DEMO.equals(a.dynamicSource)&&!sources.contains(a.dynamicSource))issues.add(new Issue(label,"현재 API 연결 미확인: "+a.dynamicSource));
            }
            if(QuestSlots.is(a)&&quests.stream().noneMatch(q->q.id().equals(a.questId)))issues.add(new Issue(label,"등록된 퀘스트 없음"));
            try{for(String f:refs(a))if(assets.add(f)&&!validPng(f))issues.add(new Issue(label,"미디어 파일 오류: "+f));}
            catch(RuntimeException e){issues.add(new Issue(label,"미디어 설정 오류"));}
            if(issues.size()>=200){issues.add(new Issue("검사 한도","200개 이상 · 앞의 문제부터 수정"));break;}
        }
        if(issues.size()>201)return List.copyOf(issues.subList(0,201));
        return List.copyOf(issues);
    }
}
