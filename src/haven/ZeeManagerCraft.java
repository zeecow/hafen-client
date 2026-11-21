package haven;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@SuppressWarnings("deprecation")
public class ZeeManagerCraft extends ZeeThread{

    /*
            FEASTING LOG WINDOW
         */
    static Window windowFeasting;
    public static void feastingMsgStatGained(String msg) {

        int y = 20;
        if (windowFeasting==null){
            windowFeasting = new ZeeWindow(Coord.of(120,100),"Feasting Log"){
                @Override
                public void reqclose() {
                    super.reqclose();
                    windowFeasting = null;
                }
            };
            ZeeConfig.gameUI.add(windowFeasting,300,300);
            if (!mapDrinkCount.isEmpty())
                feastingDrinkBuffLabelUpd();
            windowFeasting.add(new Label(" * * * * gains * * * * "),0,y);
            mapDrinkCount.clear();
        }

        //stat name
        String newStatName = msg.replaceAll("You gained ","").replaceAll("\\s\\+\\d.*$","").strip();

        //stat gain
        int newStatNum = Integer.parseInt(msg.replaceAll("[^\\d]+","").strip());

        //println("name: "+newStatName+" , num: "+newStatNum);

        //update existing stat label
        boolean labelExists = false;
        for (Label label : windowFeasting.children(Label.class)) {
            if (label.c.y == Y_DRINKS_LBL)//drink buffs
                continue;
            y += 17;
            if (label.texts.contains("gains"))
                continue;
            // update label color and text
            if (label.texts.startsWith(newStatName)){
                labelExists = true;
                label.setcolor(Color.green);
                int labelNum = Integer.parseInt(label.texts.replaceAll("[^\\d]+","").strip());
                label.settext(newStatName+" +"+(labelNum+newStatNum));
            }
            // restore label color
            else {
                label.setcolor(Color.white);
            }
        }

        //create new stat label
        if (!labelExists){
            Label l = new Label(newStatName+" +"+newStatNum, CharWnd.attrf);
            l.setcolor(Color.green);
            windowFeasting.add(l,0,y);
        }

        windowFeasting.pack();
    }

    static HashMap<String,Integer> mapDrinkCount = new HashMap<>();
    static String lastDrinkCharName ="";
    public static void feastingDrinkBuffChanged(String drinkName, int drinkCount){

        // char switch clears drink map
        if (!lastDrinkCharName.contentEquals(ZeeSess.charSwitchCurPlayingChar)) {
            mapDrinkCount.clear();
            lastDrinkCharName = ZeeSess.charSwitchCurPlayingChar;
        }

        // count drinks
        if (drinkCount==0)
            mapDrinkCount.remove(drinkName);
        else
            mapDrinkCount.put(drinkName,drinkCount);

        // update feast window
        if (windowFeasting!=null)
            feastingDrinkBuffLabelUpd();
    }

    private static int Y_DRINKS_LBL = 2;
    private static void feastingDrinkBuffLabelUpd() {
        String str = "";
        for (Map.Entry<String, Integer> entry : mapDrinkCount.entrySet()) {
            str += entry.getKey() + entry.getValue() + " ";
        }
        str = str.strip();

        boolean labelExists  = false;
        for (Label label : windowFeasting.children(Label.class)) {
            if (label.c.y == Y_DRINKS_LBL){
                labelExists = true;
                label.settext(str);
                break;
            }
        }
        if (!labelExists){
            windowFeasting.add(new Label(str),0, Y_DRINKS_LBL);
        }
    }


    static void craftWindowClosed() {
        ZeeConfig.makeWindow = null;
    }




    static boolean isCraftRecording =false, craftRecPlaying=false;
    static Window winCraftRec = null;
    static List<CraftRecStep> craftRecSteps;
    static void windowCraftRecorder() {
        String winTitle = "Craft recorder";
        winCraftRec = ZeeConfig.getWindow(winTitle);
        if (winCraftRec!=null)
            return;
        isCraftRecording = true;
        //window
        winCraftRec = ZeeConfig.gameUI.add(new Window(Coord.of(230, 170), winTitle) {
            public void wdgmsg(String msg, Object... args) {
                if (msg.contentEquals("close")) {
                    craftRecExit();
                    this.reqdestroy();
                }
            }
        }, ZeeConfig.gameUI.sz.div(3));
        winCraftRec.add(new Label("select mats from containers, click start "),0,0);
        // btn start
        Widget wdg = winCraftRec.add(new ZeeWindow.ZeeButton("start"){
            @Override
            public void wdgmsg(String msg, Object... args) {
                if (msg.contentEquals("activate")){
                    craftRecStart();
                }
            }
        },0,15);
        // btn reset
        winCraftRec.add(new ZeeWindow.ZeeButton("clear"){
            @Override
            public void wdgmsg(String msg, Object... args) {
                if (msg.contentEquals("activate")){
                    if (craftRecPlaying) // let player cancel click instead
                        return;
                    if (craftRecSteps==null)
                        return;
                    for (CraftRecStep step : craftRecSteps) {
                        ZeeConfig.removeGobText(step.gob);
                    }
                    craftRecSteps.clear();
                    craftRecWinUpdate();
                }
            }
        },wdg.c.x+wdg.sz.x+3,15);
        // scrollport steps
        winCraftRec.add(new Scrollport(Coord.of(225, 125)), 0, 40);
    }
    static void craftRecGobClicked(Gob gob) {
        if (craftRecPlaying)
            return;
        String name = gob.getres().name;
        if (ZeeManagerGobs.isGobCraftingContainer(name) || ZeeManagerGobs.isGobStockpile(name)
                || name.contains("/cauldron") || name.endsWith("/crucible")
                || ZeeManagerGobs.isGobFireSource(gob) )
        {
            if (craftRecSteps == null)
                craftRecSteps = new ArrayList<>();
            if (craftRecGet(gob)==null)
                craftRecSteps.add(new CraftRecStep(gob));
        }
        craftRecWinUpdate();
    }
    static void craftRecItemAdd(GItem i) {
        if (craftRecPlaying || craftRecSteps==null || craftRecSteps.isEmpty())
            return;
        craftRecSteps.get(craftRecSteps.size()-1).itemsMainInv.add(i.getres().name);
        craftRecWinUpdate();
    }
    static void craftRecWinUpdate() {
        Scrollport scrollport = winCraftRec.getchild(Scrollport.class);
        if (scrollport==null){
            println("no scrollport?");
            return;
        }
        // clear scrollport items
        for (Widget w : scrollport.cont.children(Widget.class)) {
            w.remove();
        }
        int x=0, y=20;
        for (int i = 0; i < craftRecSteps.size(); i++) {
            CraftRecStep step = craftRecSteps.get(i);
            String basename = step.gob.getres().basename();
            scrollport.cont.add(new Label(basename + " " + i),x,y);
            ZeeConfig.addGobText(step.gob,basename +" "+ i);
            y += 15;
            for (int i1 = 0; i1 < step.itemsMainInv.size(); i1++) {
                String itemResName = step.itemsMainInv.get(i1);
                // if item name, add icon
                if (itemResName.contains("/invobjs/")) {
                    BufferedImage img = Loading.waitfor(Resource.remote().load(itemResName)).flayer(Resource.imgc).scaled();
                    scrollport.cont.add(new IButton(img,img), x + 15 + (i1 * img.getWidth()), y);
                    if (i1 == step.itemsMainInv.size() - 1) // last item padding
                        y += img.getHeight();
                }else {
                    scrollport.cont.add(new Label(itemResName), x + 15, y);
                    y += 15;
                }
            }
        }
    }
    static void craftRecStart() {
        if(craftRecPlaying)
            return;
        if(craftRecSteps==null || craftRecSteps.isEmpty()){
            ZeeConfig.msgError("no crafting steps recorded");
            return;
        }
        List<Button> btns = ZeeConfig.makeWindow.children(Button.class).stream().filter(button -> button.text.text.contentEquals("Craft")).toList();
        if (btns.isEmpty()){
            println("craftRecStart > craft button not found");
            return;
        }
        new ZeeThread(){
            public void run() {
                try {
                    craftRecPlaying = true;
                    ZeeConfig.addPlayerText("craftrec");
                    Button craftButton = btns.get(0);
                    do {
                        // craft item
                        craftButton.click();
                        sleep(PING_MS);
                        if(!waitPlayerPoseNotInList(ZeeConfig.POSE_PLAYER_DRINK,
                                ZeeConfig.POSE_PLAYER_CRAFT,
                                ZeeConfig.POSE_PLAYER_CAULDRON_STIR,
                                ZeeConfig.POSE_PLAYER_PAN_FRYING))
                        {
                            println("couldnt wait crafting pose");
                            craftRecExit();
                            return;
                        }
                        // craft error
                        if (ZeeConfig.lastUiMsg.contains("You do not have all the ingredients")
                            || ZeeConfig.lastUiMsg.contains("need to be using"))
                        {
                            if ( now() - ZeeConfig.lastUIMsgMs < 1000 ){
                                break;
                            }
                        }
                        //ZeeConfig.lastUiMsg
                        if (isCancelClick())
                            break;
                        // prepare for next craft
                        for (int i = 0; i < craftRecSteps.size(); i++) {
                            CraftRecStep step = craftRecSteps.get(i);
                            String resName = step.gob.getres().name;
                            boolean isLastStep = (i == craftRecSteps.size() - 1);
                            boolean isWorkstation = resName.contains("terobjs/cauldron")
                                    || resName.endsWith("/brazier")
                                    || resName.endsWith("/bonfire");
                            if (isLastStep && isWorkstation){
                                // open cauldron,brazier,bonfire
                                if(!ZeeManagerGobs.clickGobPetal(step.gob,0)){
                                    println("couldnt click petal for gob "+resName);
                                    craftRecExit();
                                    return;
                                }
                                waitWindowOpened();
                            }
                            else {
                                // right click container
                                ZeeManagerGobs.gobClick(step.gob, 3);
                                prepareCancelClick();
                                // wait window open
                                Window winOpen = waitWindowOpened();
                                sleep(PING_MS);//wait sel upd?
                                if (isCancelClick())
                                    break;
                                if (winOpen == null) {
                                    println("couldnt wait window opened?");
                                    craftRecExit();
                                    return;
                                }
                                // select item(s) from window
                                for (String itemName : step.itemsMainInv) {
                                    List<WItem> itemsAvailable = winOpen.getchild(Inventory.class).getWItemsByNameEndsWith(itemName);
                                    if (itemsAvailable == null || itemsAvailable.isEmpty()) {
                                        ZeeConfig.msgLow("window had no item: " + itemName);
                                        craftRecExit();
                                        return;
                                    }
                                    // transfer item to inv, close window
                                    itemsAvailable.get(itemsAvailable.size() - 1).item.wdgmsg("transfer", Coord.z);
                                    sleep(PING_MS*2);
                                    if (isCancelClick())
                                        break;
                                }
                                if (isCancelClick())
                                    break;
                                // keep last window open...
                                boolean craftWithOpenWindow = step.itemsMainInv.isEmpty() && isLastStep;
                                if (craftWithOpenWindow) {
                                    //println("craft with open window from container or stockpile");
                                    continue;
                                }
                                // ... or close window before crafting
                                lastWindowOpened = null;
                                winOpen.reqdestroy();
                                sleep(PING_MS);
                                ZeeConfig.clickCoord(ZeeConfig.getPlayerCoord(), 1);//really close window
                                prepareCancelClick();
                                sleep(PING_MS);
                                if (isCancelClick())
                                    break;
                            }
                        }
                    }while(!isCancelClick());
                } catch (Exception e) {
                    e.printStackTrace();
                }
                craftRecPlaying = false;
                ZeeConfig.removePlayerText();
            }
        }.start();
    }
    static void craftRecExit() {
        isCraftRecording = false;
        craftRecPlaying = false;
        if (winCraftRec!=null)
            winCraftRec.reqdestroy();
        winCraftRec = null;
        if (craftRecSteps!=null)
            for (CraftRecStep step : craftRecSteps) {
                ZeeConfig.removeGobText(step.gob);
            }
        craftRecSteps = null;
    }
    static CraftRecStep craftRecGet(Gob gob1){
        if (craftRecSteps==null || craftRecSteps.isEmpty())
            return null;
        for (CraftRecStep step : craftRecSteps) {
            if (step.gob.equals(gob1))
                return step;
        }
        return null;
    }
    private static class CraftRecStep {
        Gob gob;
        List<String> itemsMainInv;
        public CraftRecStep(Gob g) {
            this.gob = g;
            itemsMainInv = new ArrayList<>();
        }
    }


    public static void println(String s) {
        System.out.println(s);
    }

}
