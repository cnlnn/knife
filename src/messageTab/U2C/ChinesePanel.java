package messageTab.U2C;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;

import org.apache.commons.text.StringEscapeUtils;

import com.bit4woo.utilbox.burp.HelperPlus;
import com.bit4woo.utilbox.utils.JsonUtils;
import com.bit4woo.utilbox.utils.TextUtils;

import burp.BurpExtender;
import burp.ITextEditor;

public class ChinesePanel extends JPanel {

	private final JButton buttonChangeEncoding;
	private final JButton buttonPreviousPage;
	private final JButton buttonnextPage;
	private final ITextEditor textArea;
	boolean isRequest;
	private final ChineseTab chineseTab;

	private int currentPage = 1;
	private final JLabel currentPageLabel = new JLabel(" "+ currentPage+" ");
	private int maxPage;

	ChinesePanel(ChineseTab chineseTab) {

		this.chineseTab = chineseTab;
		setBorder(new EmptyBorder(5, 5, 5, 5));
		setLayout(new BorderLayout(0, 0));

		JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));

		buttonChangeEncoding = new JButton("Change Encoding");
		buttonChangeEncoding.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				currentPage = 1;
				displayCurrentPage();
				displayInChunks(ChinesePanel.this.chineseTab.getOriginContent(), isRequest, ChinesePanel.this.chineseTab.getNextCharSet(),currentPage);
			}
		});

		buttonPreviousPage = new JButton("Previous Page");
		buttonPreviousPage.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				currentPage = currentPage -1;
				if (currentPage <=1) {
					currentPage =1;
				}
				displayCurrentPage();
				displayInChunks(ChinesePanel.this.chineseTab.getOriginContent(), isRequest, ChinesePanel.this.chineseTab.getCurrentCharSet(),currentPage);
			}
		});

		buttonnextPage = new JButton("Next Page");
		buttonnextPage.addActionListener(new ActionListener() {
			public void actionPerformed(ActionEvent e) {
				currentPage = currentPage +1;
				if (currentPage > maxPage) {
					currentPage =maxPage;
				}
				displayCurrentPage();
				displayInChunks(ChinesePanel.this.chineseTab.getOriginContent(), isRequest, ChinesePanel.this.chineseTab.getCurrentCharSet(),currentPage);
			}
		});

		buttonPanel.add(buttonChangeEncoding);
		buttonPanel.add(buttonPreviousPage);
		buttonPanel.add(currentPageLabel);
		buttonPanel.add(buttonnextPage);

		add(buttonPanel, BorderLayout.NORTH);

		// 使用Burp原生文本编辑器，自动跟随Burp的主题、字体和搜索栏样式。
		textArea = createITextEditor();
		// 文本只在本地预览区编辑，不回写原始报文。
		textArea.setEditable(true);
		add(textArea.getComponent(), BorderLayout.CENTER);
		JLabel previewNotice = new JLabel("本地编辑预览（不修改原报文）");
		previewNotice.setToolTipText("切换页码、编码或报文可能重置预览内容。");
		add(previewNotice, BorderLayout.SOUTH);
	}

	public void displayCurrentPage() {
		currentPageLabel.setText(" "+currentPage+" ");
	}
	public ITextEditor createITextEditor() {
		return BurpExtender.getCallbacks().createTextEditor();
	}

	private void setDisplayedText(String text) {
		// 将解码后的文本统一转换为UTF-8字节，交给Burp原生编辑器显示。
		byte[] displayed = text.getBytes(StandardCharsets.UTF_8);
		// Swing组件必须在事件派发线程中更新。
		if (SwingUtilities.isEventDispatchThread()) {
			textArea.setText(displayed);
		} else {
			SwingUtilities.invokeLater(() -> textArea.setText(displayed));
		}
	}

	/**
	 * 使用特定编码显示内容,变化原始编码。
	 */
	@Deprecated
	public void display(byte[] content, boolean isRequest, String currentCharset) {
		SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
			@Override
			protected Void doInBackground() throws Exception {

				try {
					byte[] newContent = handleContent(content, isRequest, currentCharset);

					try {
						setDisplayedText(new String(newContent, currentCharset));
					} catch (UnsupportedEncodingException e) {
						setDisplayedText(e.getMessage());
					}

					String text = String.format("Change Encoding: (Using %s)", currentCharset);
					SwingUtilities.invokeLater(() -> buttonChangeEncoding.setText(text));
				} catch (Exception e) {

					StringWriter sw = new StringWriter();
					PrintWriter pw = new PrintWriter(sw);
					e.printStackTrace(pw);
					String stackTrace = sw.toString();
					setDisplayedText(stackTrace);
				}
				return null;
			}
		};
		worker.execute();
	}

	public void displayInChunks(byte[] content, boolean isRequest, String currentCharset,int page) {
		SwingWorker<Void, String> worker = new SwingWorker<Void, String>() {

			@Override
			protected Void doInBackground() {

				try {
					byte[] newContent = handleContent(content, isRequest, currentCharset);

					String newContentStr = new String(newContent, currentCharset);
					int chunkSize = 1024 * 50; // 每页显示5 KB的内容

					// 计算最大页码数
					maxPage = (int) Math.ceil((double) newContentStr.length() / chunkSize);

					int start = (page - 1) * chunkSize;
					int end = Math.min(start + chunkSize, newContentStr.length());

					if (start >= newContentStr.length()) {
						setDisplayedText(""); // 如果超出内容长度，显示为空
					} else {
						setDisplayedText(newContentStr.substring(start, end));
					}

				} catch (UnsupportedEncodingException e) {
					setDisplayedText(e.getMessage());
				} catch (Exception e) {
					StringWriter sw = new StringWriter();
					PrintWriter pw = new PrintWriter(sw);
					e.printStackTrace(pw);
					String stackTrace = sw.toString();
					setDisplayedText(stackTrace);
				}
				return null;
			}

			@Override
			protected void done() {
				buttonChangeEncoding.setText(String.format("Change Encoding: (Using %s)", currentCharset));
			}

		};
		worker.execute();
	}

	/**
	 * 如果有Unicode编码的内容，就进行escape操作，否则内容和原始内容一致。
	 *
	 * @param content
	 * @param isRequest
	 * @return
	 */
	public static byte[] handleContent(byte[] content, boolean isRequest, String charSet) {

		byte[] displayContent = content;
		HelperPlus getter = BurpExtender.getHelperPlus();

		try {

			String contentStr = new String(content, charSet);
			if (getter.isJSON(content, isRequest)) {
				////先尝试进行JSON格式的美化，如果其中有Unicode编码也会自动完成转换
				try {
					byte[] body = HelperPlus.getBody(isRequest, content);
					byte[] newBody = JsonUtils.pretty(new String(body, charSet)).getBytes(charSet);

					displayContent = getter.UpdateBody(isRequest, displayContent, newBody);
					return displayContent;//如果JSON美化成功，主动返回。
				} catch (Exception e) {

				}
			} else {
				int i = 0;
				while (TextUtils.needUnicodeConvert(contentStr) && i < 3) {
					int oldLength = contentStr.length();
					contentStr = StringEscapeUtils.unescapeJava(contentStr);
					i++;
					int newLength = contentStr.length();
					if (oldLength == newLength) {
						break;
					}
				}

				displayContent = contentStr.getBytes(charSet);
			}

		} catch (Exception e1) {
			e1.printStackTrace();
		}
		return displayContent;
	}

}
