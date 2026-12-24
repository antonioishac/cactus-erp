package br.com.cactusdigital.erp.common.report;

import br.com.cactusdigital.erp.common.report.ColunaRelatorio.Tipo;
import br.com.cactusdigital.erp.common.report.ResultadoRelatorio.Linha;
import br.com.cactusdigital.erp.common.report.ResultadoRelatorio.TipoLinha;
import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.design.JRDesignBand;
import net.sf.jasperreports.engine.design.JRDesignConditionalStyle;
import net.sf.jasperreports.engine.design.JRDesignElement;
import net.sf.jasperreports.engine.design.JRDesignExpression;
import net.sf.jasperreports.engine.design.JRDesignField;
import net.sf.jasperreports.engine.design.JRDesignImage;
import net.sf.jasperreports.engine.design.JRDesignParameter;
import net.sf.jasperreports.engine.design.JRDesignSection;
import net.sf.jasperreports.engine.design.JRDesignStyle;
import net.sf.jasperreports.engine.design.JRDesignTextField;
import net.sf.jasperreports.engine.design.JasperDesign;
import net.sf.jasperreports.engine.type.HorizontalTextAlignEnum;
import net.sf.jasperreports.engine.type.OrientationEnum;
import net.sf.jasperreports.engine.type.TextAdjustEnum;

/** Monta em código o layout A4 paisagem de um {@link ResultadoRelatorio} (colunas variáveis, sem .jrxml). */
final class LayoutDinamico {

    private static final int LARGURA = 802;
    private static final int ALTURA_LINHA = 14;
    private static final String ROTULO = "_rotulo";
    private static final String DESTAQUE = "_destaque";

    private LayoutDinamico() {
    }

    static List<Map<String, ?>> linhas(ResultadoRelatorio resultado) {
        List<Map<String, ?>> saida = new ArrayList<>(resultado.linhas().size());
        for (Linha linha : resultado.linhas()) {
            Map<String, Object> mapa = new LinkedHashMap<>();
            mapa.put(ROTULO, linha.rotulo());
            mapa.put(DESTAQUE, linha.tipo() != TipoLinha.DETALHE);
            for (ColunaRelatorio c : resultado.colunas()) {
                Object v = linha.valores().get(c.chave());
                Object convertido = null;
                if (v != null) {
                    convertido = switch (c.tipo()) {
                        case NUMERO, MOEDA -> MotorRelatorio.numero(v);
                        case DATA -> java.sql.Date.valueOf(MotorRelatorio.data(v));
                        case TEXTO -> v.toString();
                    };
                }
                mapa.put(c.chave(), convertido);
            }
            saida.add(mapa);
        }
        return saida;
    }

    static JasperDesign desenhar(ResultadoRelatorio resultado, boolean planilha) throws JRException {
        JasperDesign design = new JasperDesign();
        design.setName("dinamico");
        design.setPageWidth(842);
        design.setPageHeight(595);
        design.setOrientation(OrientationEnum.LANDSCAPE);
        design.setColumnWidth(LARGURA);
        design.setLeftMargin(20);
        design.setRightMargin(20);
        design.setTopMargin(20);
        design.setBottomMargin(20);
        design.setIgnorePagination(planilha);

        for (String nome : List.of("P_EMPRESA_NOME", "P_EMPRESA_DOC", "P_EMITIDO_POR", "P_TITULO", "P_FILTROS",
                "P_DATA_GERACAO")) {
            parametro(design, nome, String.class);
        }
        parametro(design, "P_LOGO", java.awt.Image.class);

        JRDesignStyle estilo = new JRDesignStyle();
        estilo.setName("linha");
        estilo.setDefault(true);
        estilo.setFontSize(8f);
        JRDesignConditionalStyle negrito = new JRDesignConditionalStyle();
        negrito.setConditionExpression(new JRDesignExpression("$F{" + DESTAQUE + "}"));
        negrito.setBold(Boolean.TRUE);
        negrito.setForecolor(new Color(0x14, 0x53, 0x2d));
        estilo.addConditionalStyle(negrito);
        design.addStyle(estilo);

        campo(design, ROTULO, String.class);
        campo(design, DESTAQUE, Boolean.class);
        for (ColunaRelatorio c : resultado.colunas()) {
            campo(design, c.chave(), switch (c.tipo()) {
                case NUMERO, MOEDA -> java.math.BigDecimal.class;
                case DATA -> java.util.Date.class;
                case TEXTO -> String.class;
            });
        }

        boolean comRotulo = resultado.linhas().stream().anyMatch(l -> l.tipo() != TipoLinha.DETALHE);
        int pesos = (comRotulo ? 3 : 0) + resultado.colunas().stream().mapToInt(LayoutDinamico::peso).sum();

        JRDesignBand titulo = new JRDesignBand();
        titulo.setHeight(80);
        JRDesignImage logo = new JRDesignImage(design);
        posicionar(logo, 0, 0, 60, 40);
        logo.setExpression(new JRDesignExpression("$P{P_LOGO}"));
        titulo.addElement(logo);
        titulo.addElement(cabecalho("$P{P_EMPRESA_NOME}", 68, 0, 500, 12f, true));
        titulo.addElement(cabecalho("$P{P_EMPRESA_DOC}", 68, 16, 500, 8f, false));
        titulo.addElement(cabecalho("$P{P_TITULO}", 68, 28, 500, 11f, true));
        titulo.addElement(cabecalho("\"Emitido em \" + $P{P_DATA_GERACAO} + \" por \" + $P{P_EMITIDO_POR}",
                568, 0, 234, 8f, false));
        JRDesignTextField filtros = cabecalho("$P{P_FILTROS}", 0, 46, LARGURA, 8f, false);
        filtros.setHeight(32);
        titulo.addElement(filtros);
        design.setTitle(titulo);

        JRDesignBand colunas = new JRDesignBand();
        colunas.setHeight(ALTURA_LINHA);
        JRDesignBand detalhe = new JRDesignBand();
        detalhe.setHeight(ALTURA_LINHA);
        int x = 0;
        if (comRotulo) {
            int largura = LARGURA * 3 / pesos;
            detalhe.addElement(celula("$F{" + ROTULO + "}", x, largura, null));
            x += largura;
        }
        for (ColunaRelatorio c : resultado.colunas()) {
            int largura = LARGURA * peso(c) / pesos;
            JRDesignTextField th = cabecalho("\"" + escapar(c.titulo()) + "\"", x, 0, largura, 8f, true);
            JRDesignTextField td = celula("$F{" + c.chave() + "}", x, largura, switch (c.tipo()) {
                case MOEDA -> "#,##0.00";
                case NUMERO -> "#,##0.###";
                case DATA -> "dd/MM/yyyy";
                case TEXTO -> null;
            });
            if (c.tipo() == Tipo.NUMERO || c.tipo() == Tipo.MOEDA) {
                th.setHorizontalTextAlign(HorizontalTextAlignEnum.RIGHT);
                td.setHorizontalTextAlign(HorizontalTextAlignEnum.RIGHT);
            }
            colunas.addElement(th);
            detalhe.addElement(td);
            x += largura;
        }
        design.setColumnHeader(colunas);
        ((JRDesignSection) design.getDetailSection()).addBand(detalhe);
        return design;
    }

    private static int peso(ColunaRelatorio coluna) {
        return coluna.tipo() == Tipo.TEXTO ? 3 : 2;
    }

    private static String escapar(String texto) {
        return texto.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static void parametro(JasperDesign design, String nome, Class<?> classe) throws JRException {
        JRDesignParameter p = new JRDesignParameter();
        p.setName(nome);
        p.setValueClass(classe);
        design.addParameter(p);
    }

    private static void campo(JasperDesign design, String nome, Class<?> classe) throws JRException {
        JRDesignField f = new JRDesignField();
        f.setName(nome);
        f.setValueClass(classe);
        design.addField(f);
    }

    private static void posicionar(JRDesignElement e, int x, int y, int largura, int altura) {
        e.setX(x);
        e.setY(y);
        e.setWidth(largura);
        e.setHeight(altura);
    }

    private static JRDesignTextField cabecalho(String expressao, int x, int y, int largura, float fonte, boolean negrito) {
        JRDesignTextField t = new JRDesignTextField();
        posicionar(t, x, y, largura, ALTURA_LINHA);
        t.setExpression(new JRDesignExpression(expressao));
        t.setFontSize(fonte);
        t.setBold(negrito);
        t.setBlankWhenNull(true);
        return t;
    }

    private static JRDesignTextField celula(String expressao, int x, int largura, String padrao) {
        JRDesignTextField t = new JRDesignTextField();
        posicionar(t, x, 0, largura, ALTURA_LINHA);
        t.setExpression(new JRDesignExpression(expressao));
        t.setPattern(padrao);
        t.setBlankWhenNull(true);
        t.setTextAdjust(TextAdjustEnum.STRETCH_HEIGHT);
        return t;
    }
}
