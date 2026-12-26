package org.telegram.messenger;
import static org.telegram.messenger.TelegyouDownloads.boost;

public class DownloadPolicyTest {
    public static void main(String[] args) {
        assert boost(0,true,false,90000,90,false,false,false)==0;
        assert boost(1,true,false,9000,90,false,false,false)==0;
        assert boost(1,true,false,15000,90,false,false,false)==25;
        assert boost(1,true,false,90000,90,false,false,false)==50;
        assert boost(1,false,true,90000,90,false,false,false)==0;
        assert boost(2,false,true,90000,90,false,false,false)==50;
        assert boost(3,false,false,90000,90,false,false,false)==0;
        assert boost(3,true,false,90000,90,false,false,false)==50;
        for(int i=1;i<=3;i++){
            assert boost(i,true,false,90000,20,false,false,false)==0;
            assert boost(i,true,false,90000,90,true,false,false)==0;
            assert boost(i,true,false,90000,90,false,true,false)==0;
            assert boost(i,true,true,90000,90,false,false,true)==0;
        }
    }
}
