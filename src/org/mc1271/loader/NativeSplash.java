package org.mc1271.loader;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

final class NativeSplash {
    private JFrame frame;
    private JTextArea trace;
    private JLabel phase;
    private JProgressBar progress;
    private volatile boolean closed;
    static NativeSplash open() throws Exception {
        NativeSplash window=new NativeSplash();
        SwingUtilities.invokeAndWait(window::create);
        return window;
    }
    private void create(){
        frame=new JFrame("MC1271 STUDIO | Native Loader 1.1.0");
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new java.awt.event.WindowAdapter(){@Override public void windowClosed(java.awt.event.WindowEvent ev){closed=true;}});
        JPanel main=new JPanel(new BorderLayout(12,12));main.setBorder(new EmptyBorder(22,24,22,24));main.setBackground(new Color(12,23,37));
        JPanel header=new JPanel();header.setOpaque(false);header.setLayout(new BoxLayout(header,BoxLayout.Y_AXIS));
        JLabel mark=new JLabel("MC1271  STUDIO");mark.setFont(new Font("SansSerif",Font.BOLD,32));mark.setForeground(new Color(91,230,186));header.add(mark);
        JLabel version=new JLabel("NATIVE  LOADER  1.1.0   /   MINECRAFT JAVA 26.3");version.setFont(new Font("SansSerif",Font.PLAIN,13));version.setForeground(Color.WHITE);header.add(version);
        header.add(Box.createVerticalStrut(14));
        phase=new JLabel("Initializing the Java loader");phase.setForeground(Color.WHITE);phase.setFont(new Font("SansSerif",Font.BOLD,13));header.add(phase);
        main.add(header,BorderLayout.NORTH);
        trace=new JTextArea(13,64);trace.setEditable(false);trace.setFont(new Font("Monospaced",Font.PLAIN,12));trace.setBackground(new Color(7,15,25));trace.setForeground(new Color(190,232,220));trace.setLineWrap(true);trace.setWrapStyleWord(true);trace.setBorder(new EmptyBorder(8,9,8,9));
        JScrollPane scroll=new JScrollPane(trace);scroll.setBorder(BorderFactory.createLineBorder(new Color(44,75,99)));main.add(scroll,BorderLayout.CENTER);
        JPanel bottom=new JPanel(new BorderLayout(12,10));bottom.setOpaque(false);progress=new JProgressBar();progress.setIndeterminate(true);bottom.add(progress,BorderLayout.NORTH);
        JLabel note=new JLabel("Verified file / entrypoint events. Mojang supplies the original game splash.");note.setForeground(new Color(173,190,204));note.setFont(new Font("SansSerif",Font.PLAIN,11));bottom.add(note,BorderLayout.CENTER);
        JButton hide=new JButton("Hide / 隐藏");hide.addActionListener(ev->frame.dispose());bottom.add(hide,BorderLayout.EAST);main.add(bottom,BorderLayout.SOUTH);
        frame.setContentPane(main);frame.pack();frame.setMinimumSize(new Dimension(560,330));frame.setLocationRelativeTo(null);frame.setVisible(true);
    }
    void line(String text){
        if(closed)return;SwingUtilities.invokeLater(()->{
            if(closed)return;phase.setText(text.length()>92?text.substring(0,92)+"…":text);
            trace.append(text+System.lineSeparator());if(trace.getDocument().getLength()>60000)try{trace.getDocument().remove(0,12000);}catch(javax.swing.text.BadLocationException ignored){}
            trace.setCaretPosition(trace.getDocument().getLength());
        });
    }
    void handoff(){SwingUtilities.invokeLater(()->{if(!closed){progress.setIndeterminate(false);phase.setText("Handing off to original Minecraft");frame.dispose();}});}
    void failure(){
        if(closed)return;
        CountDownLatch shown=new CountDownLatch(1);
        SwingUtilities.invokeLater(()->{if(!closed){progress.setIndeterminate(false);phase.setForeground(new Color(254,131,119));phase.setText("Startup failed. See log.");}shown.countDown();});
        try{shown.await(1,TimeUnit.SECONDS);Thread.sleep(3500);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}
        handoff();
    }
}
