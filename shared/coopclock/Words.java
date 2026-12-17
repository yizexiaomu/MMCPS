package coopclock;

import arc.Core;
import java.util.*;

/** Match the longest UI phrase at each position. Leave markup, IDs and numbers intact. */
public final class Words{
    private static final Map<Character,List<String>> prefixes=new HashMap<>();
    private static final Map<String,String> values=new HashMap<>();
    private static String override="auto";
    static{
        String[] all=Dictionary.entries;
        for(int i=0;i<all.length;i+=2){
            String key=all[i];
            values.put(key,"<skip>".equals(all[i+1])?"":all[i+1]);
            prefixes.computeIfAbsent(key.charAt(0),k->new ArrayList<>()).add(key);
        }
        for(List<String> group:prefixes.values())group.sort((a,b)->Integer.compare(b.length(),a.length()));
    }
    public static void language(String lang){override=lang;}
    public static boolean english(){
        if(!"auto".equals(override))return "en".equals(override);
        String lang=Core.settings.getString("locale","default");
        if("default".equals(lang))lang=Locale.getDefault().getLanguage();
        return lang.startsWith("en");
    }
    public static String ui(String value){return english()?en(value):value;}
    public static String en(String text){
        if(text==null)return "";
        String whole=values.get(text);
        if(whole!=null)return whole;
        StringBuilder result=new StringBuilder(text.length()+30);
        for(int i=0;i<text.length();){
            char ch=text.charAt(i);
            List<String> keys=prefixes.get(ch);
            String match=null;
            if(keys!=null)for(String key:keys)if(text.startsWith(key,i)){match=key;break;}
            if(match==null){result.append(ch);i++;continue;}
            String replacement=values.get(match);
            if(result.length()>0&&!replacement.isEmpty()&&Character.isLetterOrDigit(result.charAt(result.length()-1))&&Character.isLetterOrDigit(replacement.charAt(0)))result.append(' ');
            result.append(replacement);
            i+=match.length();
        }
        return result.toString();
    }
}
