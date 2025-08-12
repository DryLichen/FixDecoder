package org.example;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import quickfix.*;
import quickfix.field.MsgType;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.Iterator;
import java.util.Scanner;

/**
 * FIX报文解析器
 */
public class FixDecoder {

    public static void main(String[] args) throws Exception {
        DataDictionary dd = new DataDictionary("MAP_v2.6.1_QuickFIX.xml");

        Scanner scanner = new Scanner(System.in);
        System.out.println("请输入 FIX 报文（以 | 分隔），输入 exit 退出：");
        int msgCount = 1;
        while (true) {
            // 命令行输入退出控制
            System.out.print("报文 #" + msgCount + " > ");
            String line = scanner.nextLine().trim();
            if (line.equalsIgnoreCase("exit")) {
                System.out.println("退出程序");
                break;
            }
            if (line.isEmpty()) continue;
            // 替换分隔符
            String fixMessage = line.replace("|", "\u0001");

            try {
                Message message = new Message(fixMessage, dd, false);
                String msgType = message.getHeader().getString(MsgType.FIELD);
                System.out.println("========== Message " + msgCount + " ==========");
                // 1.打印基本 FIX 内容
                printFields(message, dd, msgType);

                // 2.打印 Fpml 报文内容
                String xml = null;
                if (message.isSetField(1185)) {
                    xml = message.getString(1185);
                }

                if (xml != null && xml.contains("<dataDocument")) {
                    System.out.println("\n==== FpML 解析结果 ====");
                    parseFpml(xml);
                } else {
                    System.out.println("\n未检测到 FpML 报文");
                }

                System.out.println();
                msgCount++;
            } catch (InvalidMessage e) {
                System.out.println("⚠️ 解析失败: " + e.getMessage());
                System.out.println("原始报文: " + line);
                System.out.println();
            }
        }

        scanner.close();
    }

    /**
     * 解析FIX报文基本属性
     *
     * @param map
     * @param dd
     * @param msgType
     */
    private static void printFields(FieldMap map, DataDictionary dd, String msgType) {
        // 便利所有的属性字段
        Iterator<Field<?>> iterator = map.iterator();
        while (iterator.hasNext()) {
            Field<?> field = iterator.next();
            // 1.处理单个字段
            int tag = field.getTag();
            String value = field.getObject().toString();
            String tagName = dd.getFieldName(tag);
            String valueName = dd.getValueName(tag, value);
            if (!dd.isGroup(msgType,tag)){
                if (tagName == null) tagName = "UnknownField_" + tag;
                if (valueName != null) {
                    System.out.printf("%-20s (%d) = %-10s  (%s)%n", tagName, tag, value, valueName);
                } else {
                    System.out.printf("%-20s (%d) = %s%n", tagName, tag, value);
                }
            }else if (dd.isGroup(msgType,tag)) {
                // 2.处理群组字段：判断该字段是否是群组计数字段
                System.out.println("========================组字段========================");
                if (valueName != null) {
                    System.out.printf("%-20s (%d) = %-10s  (%s)%n", tagName, tag, value, valueName);
                } else {
                    System.out.printf("%-20s (%d) = %s%n", tagName, tag, value);
                }
                int groupCount = Integer.parseInt(value);

                for (int i = 1; i <= groupCount; i++) {
                    try {
                        DataDictionary.GroupInfo groupDef = dd.getGroup(msgType, tag);
                        int firstField = groupDef.getDelimiterField();

                        Group group = new Group(tag, firstField);
                        map.getGroup(i, group);

                        System.out.println("  --- Begin Group (" + tagName + ") #" + i + " ---");
                        printFields(group, dd, msgType); // 递归打印子群组
                        System.out.println("  --- End Group (" + tagName + ") #" + i + " ---");
                    } catch (FieldNotFound e) {
                        System.out.println("Failed to get group " + i + " for tag " + tag);
                    }
                }
            }
        }
    }


    /**
     * 解析IRS的Fpml属性
     * @param xml
     */
    private static void parseFpml(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();

            factory.setNamespaceAware(true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new InputSource(new StringReader(xml)));


            System.out.println("固定利率 (Fixed Rate): " + getText(doc, "fixedRateSchedule", "initialValue"));
            System.out.println("浮动利率百分比 (Floating Rate %): " + getText(doc, "spreadSchedule", "initialValue"));
            System.out.println("浮动利率点差 (Spread): " + getText(doc, "spreadSchedule", "initialValue"));
            System.out.println("浮动利率指标 (Floating Rate Index): " + getText(doc, "floatingRateIndex"));
            System.out.println("首次支付日 (First Payment Date): " + getText(doc, "firstPaymentDate"));
            System.out.println("是否假日调整 (Business Day Convention): " + getText(doc, "paymentDatesAdjustments", "businessDayConvention"));
            System.out.println("调整规则 (Date Adjustments): " + getText(doc, "dateAdjustments", "businessDayConvention"));
            System.out.println("定息时段 (Calculation Period Frequency): " + getText(doc, "calculationPeriodFrequency", "period") + ", 倍数：" + getText(doc, "calculationPeriodFrequency", "periodMultiplier"));
            System.out.println("观察日提前天数 (Fixing Days): " + getText(doc, "fixingDates", "periodMultiplier"));
            System.out.println("现金流生成方式 (Pay Relative To): " + getText(doc, "paymentDates", "payRelativeTo"));
            System.out.println("残段现金流合并方式 (Stub Period Type): " + getText(doc, "stubPeriodType"));
            System.out.println("付息频率 (Payment Frequency): " + getText(doc, "paymentFrequency", "period") + ", 倍数：" + getText(doc, "paymentFrequency", "periodMultiplier"));
            System.out.println("定息频率 (Calculation Period Frequency): " + getText(doc, "calculationPeriodFrequency", "period") + ", 倍数：" + getText(doc, "calculationPeriodFrequency", "periodMultiplier"));
            System.out.println("复利频率 (Compounding Frequency): " + getText(doc, "compoundingMethod"));
            System.out.println("利息计算方式 (Day Count Fraction): " + getText(doc, "dayCountFraction"));
            System.out.println("支付时段 (Payment Period): " + getText(doc, "paymentFrequency", "period"));
            System.out.println("支付日调整天数 (Payment Dates Adjustments): " + getText(doc, "paymentDatesAdjustments", "businessDayConvention"));
            System.out.println("计息基础 (Day Count Fraction): " + getText(doc, "dayCountFraction"));
            System.out.println("假日列表 (Business Centers): " + getBusinessCenters(doc));
            System.out.println("计息残段，前置/后置 (Stub Type): " + getText(doc, "stubPeriodType"));
            System.out.println("利率重置日 (Reset Dates): " + getText(doc, "resetDates"));
            System.out.println("月末调整 (Roll Convention): " + getText(doc, "calculationPeriodFrequency", "rollConvention"));
            System.out.println("定盘节假日 (Fixing Dates Business Centers): " + getFixingBusinessCenters(doc));
            System.out.println("摊还方式 (Amortization Method): " + getText(doc, "amortization", "amortizationMethod"));
            System.out.println("摊还形式 (Amortization Style): " + getText(doc, "amortization", "amortizationStyle"));
            System.out.println("摊还计算结构 (Amortization Calculation Method): " + getText(doc, "amortization", "calculationMethod"));
            System.out.println("摊还频率 (Amortization Frequency): " + getText(doc, "amortizationSchedule", "period") + ", 倍数：" + getText(doc, "amortizationSchedule", "periodMultiplier"));
            System.out.println("首期摊还日期 (Amortization Start Date): " + getText(doc, "amortizationSchedule", "startDate"));
            System.out.println("末期摊还日期 (Amortization End Date): " + getText(doc, "amortizationSchedule", "endDate"));
        } catch (Exception e) {
            System.out.println("FpML 解析失败: " + e.getMessage());
        }
    }

    // 获取业务中心列表
    private static String getBusinessCenters(Document doc) {
        NodeList centers = doc.getElementsByTagNameNS("*", "businessCenter");
        if (centers.getLength() == 0) return "[无]";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < centers.getLength(); i++) {
            sb.append(centers.item(i).getTextContent());
            if (i < centers.getLength() - 1) sb.append(", ");
        }
        return sb.toString();
    }

    // 获取Fixing Dates业务中心
    private static String getFixingBusinessCenters(Document doc) {
        NodeList fixingDatesList = doc.getElementsByTagNameNS("*", "fixingDates");
        if (fixingDatesList.getLength() == 0) return "[无]";
        Element fixingDates = (Element) fixingDatesList.item(0);
        NodeList centers = fixingDates.getElementsByTagNameNS("*", "businessCenter");
        if (centers.getLength() == 0) return "[无]";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < centers.getLength(); i++) {
            sb.append(centers.item(i).getTextContent());
            if (i < centers.getLength() - 1) sb.append(", ");
        }
        return sb.toString();
    }

    // 重载，带父子标签查找文本
    private static String getText(Document doc, String parent, String child) {
        NodeList list = doc.getElementsByTagNameNS("*", parent);
        if (list.getLength() > 0) {
            Element el = (Element) list.item(0);
            NodeList children = el.getElementsByTagNameNS("*", child);
            if (children.getLength() > 0) {
                return children.item(0).getTextContent();
            }
        }
        return "[未找到:" + parent + "/" + child + "]";
    }

    // 重载，只传标签名找文本
    private static String getText(Document doc, String tag) {
        NodeList list = doc.getElementsByTagNameNS("*", tag);
        if (list.getLength() > 0) {
            return list.item(0).getTextContent();
        }
        return "[未找到:" + tag + "]";
    }
}

