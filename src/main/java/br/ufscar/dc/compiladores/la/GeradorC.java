package br.ufscar.dc.compiladores.la;
import java.util.HashMap;

public class GeradorC extends LAParserBaseVisitor<Void> {

    public StringBuilder saida = new StringBuilder();
    public TabelaDeSimbolos tabela = new TabelaDeSimbolos();
    public StringBuilder funcoes = new StringBuilder();
    public HashMap<String, java.util.ArrayList<String>> tiposRegistro = new HashMap<>();

    // Mapeamento principal do algoritmo
    @Override
    public Void visitPrograma(LAParser.ProgramaContext ctx) {
        saida.append("#include <stdio.h>\n");
        saida.append("#include <stdlib.h>\n");
        saida.append("#include <string.h>\n\n");


        // gera funções e procedimentos
        visit(ctx.declaracoes());

        // coloca funções antes da main
        saida.append(funcoes);

        saida.append("int main() {\n");

        // Visita o corpo do algoritmo (declarações locais e comandos)
        visitCorpo(ctx.corpo());

        saida.append("\n    return 0;\n");
        saida.append("}\n");
        return null;
    }

    // Declaração de variáveis
    @Override
    public Void visitDeclaracao_local(LAParser.Declaracao_localContext ctx) {
        if (ctx.T_DECLARE() != null) {
            String tipoLA = ctx.variavel().tipo().getText();

            // Verifica se é ponteiro
            boolean isPonteiro = false;
            if (tipoLA.startsWith("^")) {
                isPonteiro = true;
                tipoLA = tipoLA.substring(1);
            }

            // Se a declaração for um registro inline
            // Se a declaração for um registro inline
            if (ctx.variavel().tipo().registro() != null) {
                for (var identCtx : ctx.variavel().identificador()) {
                    String nomeVar = identCtx.getText();
                    saida.append("    struct {\n");

                    // Lê os campos internos do registro
                    for (var varCtx : ctx.variavel().tipo().registro().variavel()) {
                        String tipoCampoLA = varCtx.tipo().getText();
                        TabelaDeSimbolos.TipoLA tipoCampo = getTipoLA(tipoCampoLA);
                        String tipoCampoC = (tipoCampo == TabelaDeSimbolos.TipoLA.INTEIRO) ? "int" :
                                (tipoCampo == TabelaDeSimbolos.TipoLA.REAL) ? "float" : "char";

                        for (var idCampoCtx : varCtx.identificador()) {
                            String nomeCampo = idCampoCtx.getText();

                            // NOVO: Limpa colchetes antes de salvar na tabela
                            String nomeTabela = (nomeVar + "." + nomeCampo).replaceAll("\\[.*?\\]", "");
                            tabela.adicionar(nomeTabela, tipoCampo, TabelaDeSimbolos.Categoria.VARIAVEL);

                            if (tipoCampo == TabelaDeSimbolos.TipoLA.LITERAL) {
                                saida.append("        ").append(tipoCampoC).append(" ").append(nomeCampo).append("[80];\n");
                            } else {
                                saida.append("        ").append(tipoCampoC).append(" ").append(nomeCampo).append(";\n");
                            }
                        }
                    }
                    saida.append("    } ").append(nomeVar).append(";\n");
                }
            }
            // Se for um tipo básico ou tipo customizado
            else {
                TabelaDeSimbolos.TipoLA tipo = getTipoLA(tipoLA);
                String tipoC = "";

                if (tipo == TabelaDeSimbolos.TipoLA.INTEIRO) tipoC = "int";
                else if (tipo == TabelaDeSimbolos.TipoLA.REAL) tipoC = "float";
                else if (tipo == TabelaDeSimbolos.TipoLA.LITERAL) tipoC = "char";
                else tipoC = tipoLA; // Se for tipo customizado, usa o próprio nome!

                if (isPonteiro) tipoC += "*";

                for (var identCtx : ctx.variavel().identificador()) {
                    String nome = identCtx.getText();

                    // Limpa colchetes antes de salvar na tabela
                    String nomeTabela = nome.replaceAll("\\[.*?\\]", "");
                    tabela.adicionar(nomeTabela, tipo, TabelaDeSimbolos.Categoria.VARIAVEL);

                    // Se a variável é um tipo customizado, traz os campos dela para a tabela
                    if (tiposRegistro.containsKey(tipoLA)) {
                        for (String campo : tiposRegistro.get(tipoLA)) {
                            String[] partes = campo.split(":"); // separa "nomeCampo:tipo"
                            tabela.adicionar(nomeTabela + "." + partes[0], getTipoLA(partes[1]), TabelaDeSimbolos.Categoria.VARIAVEL);
                        }
                    }

                    if (tipo == TabelaDeSimbolos.TipoLA.LITERAL) {
                        saida.append("    ").append(tipoC).append(" ").append(nome).append("[80];\n");
                    } else {
                        saida.append("    ").append(tipoC).append(" ").append(nome).append(";\n");
                    }
                }
            }
        }
        // Constantes
        else if (ctx.T_CONSTANTE() != null) {
            String nome = ctx.IDENT().getText();
            String valor = ctx.valor_constante().getText();
            saida.append("#define ").append(nome).append(" ").append(valor).append("\n");
        }
        // Criação de tipos customizados
        else if (ctx.T_TIPO() != null) {
            String nomeTipo = ctx.IDENT().getText();

            if (ctx.tipo().registro() != null) {
                saida.append("    typedef struct {\n");
                java.util.ArrayList<String> campos = new java.util.ArrayList<>();

                for (var varCtx : ctx.tipo().registro().variavel()) {
                    String tipoCampoLA = varCtx.tipo().getText();
                    String tipoCampoC = tipoCampoLA.equals("inteiro") ? "int" :
                            tipoCampoLA.equals("real") ? "float" : "char";

                    for (var idCampoCtx : varCtx.identificador()) {
                        String nomeCampo = idCampoCtx.getText();
                        // Salva para quando formos declarar variáveis deste tipo
                        campos.add(nomeCampo + ":" + tipoCampoLA);

                        if (tipoCampoLA.equals("literal")) {
                            saida.append("        ").append(tipoCampoC).append(" ").append(nomeCampo).append("[80];\n");
                        } else {
                            saida.append("        ").append(tipoCampoC).append(" ").append(nomeCampo).append(";\n");
                        }
                    }
                }
                tiposRegistro.put(nomeTipo, campos);
                saida.append("    } ").append(nomeTipo).append(";\n");
            }
        }
        return null;
    }

    // Comandos de I/O e atribuição
    @Override
    public Void visitCmdLeia(LAParser.CmdLeiaContext ctx) {
        for (var ident : ctx.identificador()) {
            String nome = ident.getText();

            // Limpa colchetes ao procurar na tabela
            String nomeTabela = nome.replaceAll("\\[.*?\\]", "");
            TabelaDeSimbolos.TipoLA tipo = tabela.verificar(nomeTabela);

            if (tipo == TabelaDeSimbolos.TipoLA.INTEIRO) {
                saida.append("    scanf(\"%d\", &").append(nome).append(");\n");
            } else if (tipo == TabelaDeSimbolos.TipoLA.REAL) {
                saida.append("    scanf(\"%f\", &").append(nome).append(");\n");
            } else if (tipo == TabelaDeSimbolos.TipoLA.LITERAL) {
                saida.append("    gets(").append(nome).append(");\n");
            }
        }
        return null;
    }

    @Override
    public Void visitCmdEscreva(LAParser.CmdEscrevaContext ctx) {
        for (var expr : ctx.expressao()) {
            String textoExpr = expr.getText();

            // Se for apenas uma string (ex: "Resultado: ")
            if (textoExpr.startsWith("\"")) {
                saida.append("    printf(").append(textoExpr).append(");\n");
            } else {
                // Se for variável ou expressão matemática, descobre a máscara correta
                TabelaDeSimbolos.TipoLA tipo = inferirTipoExpressao(expr);
                if (tipo == TabelaDeSimbolos.TipoLA.INTEIRO) {
                    saida.append("    printf(\"%d\", ").append(textoExpr).append(");\n");
                } else if (tipo == TabelaDeSimbolos.TipoLA.REAL) {
                    saida.append("    printf(\"%f\", ").append(textoExpr).append(");\n");
                } else if (tipo == TabelaDeSimbolos.TipoLA.LITERAL) {
                    saida.append("    printf(\"%s\", ").append(textoExpr).append(");\n");
                }
            }
        }
        return null;
    }

    @Override
    public Void visitCmdAtribuicao(LAParser.CmdAtribuicaoContext ctx) {
        String nomeVar = ctx.identificador().getText();
        String expressao = ctx.expressao().getText();

        // Limpa colchetes ao procurar na tabela
        String nomeTabela = nomeVar.replaceAll("\\[.*?\\]", "");
        TabelaDeSimbolos.TipoLA tipo = tabela.verificar(nomeTabela);

        // Verifica se o lado esquerdo tem o circunflexo (ponteiro)
        String ponteiro = ctx.T_CIRCUNFLEXO() != null ? "*" : "";

        // Strings em C não aceitam '=', exigem strcpy()
        if (tipo == TabelaDeSimbolos.TipoLA.LITERAL && ponteiro.isEmpty()) {
            saida.append("    strcpy(").append(nomeVar).append(", ").append(expressao).append(");\n");
        } else {
            // Adiciona o asterisco (se existir) antes do nome da variável
            saida.append("    ").append(ponteiro).append(nomeVar).append(" = ").append(expressao).append(";\n");
        }
        return null;
    }

    @Override
    public Void visitCmdSe(LAParser.CmdSeContext ctx) {
        String condicao = traduzExpressao(ctx.expressao().getText());

        saida.append("    if (").append(condicao).append(") {\n");

        boolean temSenao = false;

        // Percorremos os nós filhos para separar exatamente o que é do IF e o que é do ELSE
        for (org.antlr.v4.runtime.tree.ParseTree child : ctx.children) {
            if (child.getText().equals("senao")) {
                saida.append("    } else {\n");
                temSenao = true;
            } else if (child instanceof LAParser.CmdContext) {
                // Visita o comando (seja no if ou no else)
                visit(child);
            }
        }

        saida.append("    }\n");
        return null;
    }

    @Override
    public Void visitCmdEnquanto(LAParser.CmdEnquantoContext ctx) {
        String condicao =
                traduzExpressao(
                        ctx.expressao().getText()
                );

        saida.append("    while (")
                .append(condicao)
                .append(") {\n");

        for (var cmd : ctx.cmd()) {
            visit(cmd);
        }

        saida.append("    }\n");

        return null;
    }

    @Override
    public Void visitCmdFaca(LAParser.CmdFacaContext ctx) {
        saida.append("    do {\n");

        for (var cmd : ctx.cmd()) {
            visit(cmd);
        }

        String condicao = traduzExpressao(ctx.expressao().getText());

        saida.append("    } while (").append(condicao).append(");\n");

        return null;
    }


    @Override
    public Void visitCmdPara(LAParser.CmdParaContext ctx) {
        String var = ctx.IDENT().getText();

        String inicio = ctx.exp_aritmetica(0).getText();

        String fim = ctx.exp_aritmetica(1).getText();

        saida.append("    for (")
                .append(var)
                .append(" = ")
                .append(inicio)
                .append("; ")
                .append(var)
                .append(" <= ")
                .append(fim)
                .append("; ")
                .append(var)
                .append("++) {\n");

        for (var cmd : ctx.cmd()) {
            visit(cmd);
        }

        saida.append("    }\n");

        return null;
    }

    @Override
    public Void visitCmdCaso(LAParser.CmdCasoContext ctx) {
        String expressao = ctx.exp_aritmetica().getText();

        saida.append("    switch (").append(expressao).append(") {\n");

        // Visita os casos normais
        for (var item : ctx.selecao().item_selecao()) {
            for (var intervalo : item.constantes().numero_intervalo()) {
                int inicio = Integer.parseInt(intervalo.NUM_INT(0).getText());
                int fim = inicio;

                // Trata casos de intervalo como 1..5
                if (intervalo.NUM_INT().size() > 1) {
                    fim = Integer.parseInt(intervalo.NUM_INT(1).getText());
                }

                for (int i = inicio; i <= fim; i++) {
                    saida.append("        case ").append(i).append(":\n");
                }
            }

            for (var cmd : item.cmd()) {
                visit(cmd);
            }
            saida.append("            break;\n");
        }

        // Visita o senao (default) usando a mesma lógica dos filhos para não duplicar comandos
        boolean temSenao = false;
        for (org.antlr.v4.runtime.tree.ParseTree child : ctx.children) {
            if (child.getText().equals("senao")) {
                temSenao = true;
                saida.append("        default:\n");
            } else if (temSenao && child instanceof LAParser.CmdContext) {
                visit(child);
            }
        }

        saida.append("    }\n");
        return null;
    }

    @Override
    public Void visitDeclaracao_global(LAParser.Declaracao_globalContext ctx) {
        String nome = ctx.IDENT().getText();

        String tipoRetorno;

        if (ctx.T_FUNCAO() != null) {

            String tipoLA =
                    ctx.tipo_estendido().getText();

            switch (tipoLA) {

                case "inteiro":
                    tipoRetorno = "int";
                    break;

                case "real":
                    tipoRetorno = "float";
                    break;

                case "literal":
                    tipoRetorno = "char*";
                    break;

                case "logico":
                    tipoRetorno = "int";
                    break;

                default:
                    tipoRetorno = "void";
            }

        } else {
            tipoRetorno = "void";
        }

        saida.append("\n");
        saida.append(tipoRetorno)
                .append(" ")
                .append(nome)
                .append("(");

        if (ctx.parametros() != null) {

            boolean primeiro = true;

            for (var parametro : ctx.parametros().parametro()) {

                String tipoLA = parametro.tipo_estendido().getText();

                // Verifica se o parâmetro é um ponteiro (para não dar erro no C)
                boolean isPonteiro = false;
                if (tipoLA.startsWith("^")) {
                    isPonteiro = true;
                    tipoLA = tipoLA.substring(1);
                }

                String tipoC;

                switch (tipoLA) {
                    case "inteiro": tipoC = "int"; break;
                    case "real": tipoC = "float"; break;
                    case "literal": tipoC = "char*"; break;
                    case "logico": tipoC = "int"; break;
                    default: tipoC = "int";
                }

                // Coloca o asterisco se for ponteiro
                if (isPonteiro) tipoC += "*";

                for (var id : parametro.identificador()) {
                    if (!primeiro) {
                        saida.append(", ");
                    }

                    saida.append(tipoC)
                            .append(" ")
                            .append(id.getText());

                    primeiro = false;

                    tabela.adicionar(id.getText(), getTipoLA(tipoLA), TabelaDeSimbolos.Categoria.VARIAVEL);
                }
            }
        }

        saida.append(") {\n");

        for (var decl :
                ctx.declaracao_local()) {

            visit(decl);
        }

        for (var cmd :
                ctx.cmd()) {

            visit(cmd);
        }

        saida.append("}\n\n");




        return null;
    }

    @Override
    public Void visitCmdChamada(LAParser.CmdChamadaContext ctx) {
        saida.append("    ")
                .append(ctx.IDENT().getText())
                .append("(");

        for (int i = 0;
             i < ctx.expressao().size();
             i++) {

            if (i > 0) {
                saida.append(", ");
            }

            saida.append(
                    ctx.expressao(i).getText()
            );
        }

        saida.append(");\n");

        return null;
    }

    @Override
    public Void visitCmdRetorne(LAParser.CmdRetorneContext ctx) {
        saida.append("    return ")
                .append(
                        ctx.expressao().getText()
                )
                .append(";\n");

        return null;
    }

    // Funções auxiliares para tipagem
    private String traduzExpressao(String expr) {
        expr = expr.replace("<>", "!=");
        expr = expr.replaceAll("(?<![<>!])=(?!=)", "==");

        expr = expr.replaceAll("\\be\\b", "&&");
        expr = expr.replaceAll("\\bou\\b", "||");
        expr = expr.replaceAll("\\bnao\\b", "!");
        expr = expr.replace("^", "*"); // Converte ponteiro de leitura para C

        return expr;
    }
    
    private TabelaDeSimbolos.TipoLA getTipoLA(String tipo) {
        switch (tipo) {
            case "inteiro": return TabelaDeSimbolos.TipoLA.INTEIRO;
            case "real":  return TabelaDeSimbolos.TipoLA.REAL;
            case "literal": return TabelaDeSimbolos.TipoLA.LITERAL;
            case "logico": return TabelaDeSimbolos.TipoLA.LOGICO;
            default: return TabelaDeSimbolos.TipoLA.INVALIDO;
        }
    }

    // Acha o tipo de uma expressão baseado na primeira variável
    private TabelaDeSimbolos.TipoLA inferirTipoExpressao(LAParser.ExpressaoContext ctx) {
        String texto = ctx.getText();
        if (texto.contains("\"")) return TabelaDeSimbolos.TipoLA.LITERAL;

        BuscarVariavelVisitor buscador = new BuscarVariavelVisitor();
        TabelaDeSimbolos.TipoLA tipoEncontrado = buscador.visit(ctx);
        if (tipoEncontrado != null) return tipoEncontrado;

        if (texto.contains(".")) return TabelaDeSimbolos.TipoLA.REAL;
        return TabelaDeSimbolos.TipoLA.INTEIRO;
    }

    // "Mini visitor" para achar variáveis pro printf
    private class BuscarVariavelVisitor extends LAParserBaseVisitor<TabelaDeSimbolos.TipoLA> {
        @Override
        public TabelaDeSimbolos.TipoLA visitIdentificador(LAParser.IdentificadorContext ctx) {
            String nome = ctx.getText();
            // Limpa colchetes antes de verificar
            String nomeTabela = nome.replaceAll("\\[.*?\\]", "");
            return tabela.verificar(nomeTabela);
        }
        @Override
        protected TabelaDeSimbolos.TipoLA aggregateResult(TabelaDeSimbolos.TipoLA aggregate, TabelaDeSimbolos.TipoLA nextResult) {
            return nextResult != null ? nextResult : aggregate;
        }
    }
}