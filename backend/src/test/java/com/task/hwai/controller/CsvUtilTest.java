package com.task.hwai.controller;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CsvUtilTest {

    @Test
    void fromExtractionJson_writesOneRowPerFieldAndEscapesQuotes() {
        String json = """
                {"pages":[{"page":1,"fields":[
                  {"name":"name","value":"Asha \\"A\\" Rao","confidence":0.9},
                  {"name":"city","value":"Bengaluru, KA","confidence":0.8}]}]}
                """;

        String csv = RunController.CsvUtil.fromExtractionJson(json);

        assertThat(csv.lines()).containsExactly(
                "page,field,value,confidence",
                "1,\"name\",\"Asha \"\"A\"\" Rao\",0.9",
                "1,\"city\",\"Bengaluru, KA\",0.8");
    }

    @Test
    void fromExtractionJson_handlesMissingPages() {
        assertThat(RunController.CsvUtil.fromExtractionJson("{}")).isEqualTo("page,field,value,confidence\n");
    }
}
