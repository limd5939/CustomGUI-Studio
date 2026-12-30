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
        for(var f:l.folders)if(f!=null)groups.add(f.page+":"+f.id);
        var defaults=GuiVariables.sanitize(l.variableDefaults);
        if(l.variableDefaults==null||!defaults.equals(l.variableDefaults))issues.add(new Issue("GUI 변수","변수 이름 / 초기값 / 개수 오류"));
        Set<String> assets=new HashSet<>();
        Set<String> sources=new HashSet<>(AddonClient.state());
        for(int i=0;i<l.elements.size();i++){
            var a=l.elements.get(i);
            if(a==null){issues.add(new Issue("요소 "+(i+1),"빈 요소 데이터"));continue;}
            String label="#"+(i+1)+" · "+(a.layerName==null||a.layerName.isBlank()?a.type:a.layerName);
            if(a.w<=0||a.h<=0||a.w>4096||a.h>4096)issues.add(new Issue(label,"크기 범위 확인"));
            if(a.page>l.pages||a.targetPage>l.pages||a.targetPage< -2)issues.add(new Issue(label,"페이지 연결 확인"));
            if(a.mediaId==null||a.mediaId.isBlank()||!ids.add(a.mediaId))issues.add(new Issue(label,"요소 ID 누락 또는 중복"));
            if(a.layerGroup!=null&&!a.layerGroup.isBlank()&&!groups.contains(a.page+":"+a.layerGroup))issues.add(new Issue(label,"레이어 그룹 연결 누락"));
            if(a.visibility!=null&&a.visibility.active()&&(a.visibility.rules.size()>VisibilityRules.MAX||a.visibility.rules.stream().anyMatch(r->!VisibilityRules.valid(r))))issues.add(new Issue(label,"고급 표시 조건 값 오류"));
            if(a.visibility!=null&&a.visibility.active()&&a.visibility.rules.stream().anyMatch(r->r!=null&&"api".equals(r.type))){
                boolean inTemplate=l.elements.stream().filter(Objects::nonNull).filter(DynamicLayout::configured).anyMatch(v->DynamicLayout.template(l,v,v.dynamicTemplate).contains(a));
                if(!inTemplate)issues.add(new Issue(label,"API 행 조건은 반복 카드 안에서만 동작"));
            }
            if(a.inputControl!=null&&(!"button".equals(a.type)||!FormInput.valid(a.inputControl)||!FormInput.initialCompatible(a.inputControl,defaults.get(a.inputControl.key))))issues.add(new Issue(label,"입력 요소 변수 / 초기값 연결 확인"));
            if(("text".equals(a.type)||"button".equals(a.type))&&GuiVariables.references(a.value).stream().anyMatch(k->!defaults.containsKey(k)))issues.add(new Issue(label,"표시 변수 누락"));
            if(a.visibility!=null&&a.visibility.active()&&a.visibility.rules.stream().anyMatch(r->r!=null&&"var".equals(r.type)&&!defaults.containsKey(r.key)))issues.add(new Issue(label,"표시 조건 변수 누락"));
            if(a.clickEvents!=null&&!a.clickEvents.isEmpty()){
                if(!ClickSequences.supports(a)||a.clickEvents.size()>32)issues.add(new Issue(label,"클릭 이벤트 지원 요소 / 개수 확인"));
                for(var e:a.clickEvents){
                    if(!ClickSequences.valid(e,l.pages)||!ClickSequences.linked(e,defaults)){issues.add(new Issue(label,"클릭 이벤트 값 또는 페이지 오류"));continue;}
                    if(ClickEventRules.target(e.kind)&&targets.getOrDefault(e.value,0)!=1)
                        issues.add(new Issue(label,"이벤트 대상 없음 또는 이름 중복: "+e.value));
                }
            }
            if(DynamicLayout.configured(a)){
                if(!DynamicLayout.usable(DynamicLayout.template(l,a,a.dynamicTemplate)))issues.add(new Issue(label,"반복 카드 템플릿 연결 확인"));
                if(!dev.customgui.api.DynamicListApi.DEMO.equals(a.dynamicSource)&&!sources.contains(a.dynamicSource))issues.add(new Issue(label,"현재 API 연결 미확인: "+a.dynamicSource));
            }
            if(QuestSlots.is(a)&&QuestCatalog.sanitize(l.quests).stream().noneMatch(q->q.id().equals(a.questId)))issues.add(new Issue(label,"등록된 퀘스트 없음"));
            try{for(String f:refs(a))if(assets.add(f)&&!validPng(f))issues.add(new Issue(label,"미디어 파일 오류: "+f));}
            catch(RuntimeException e){issues.add(new Issue(label,"미디어 설정 오류"));}
            if(issues.size()>=200){issues.add(new Issue("검사 한도","200개 이상 · 앞의 문제부터 수정"));break;}
        }
        return List.copyOf(issues);
    }
}
